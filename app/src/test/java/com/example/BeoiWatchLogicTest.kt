package com.example

import com.example.domain.ResearchData
import com.example.domain.SupportLevel
import com.example.hardware.CallNotificationParser
import com.example.hardware.CallPhase
import com.example.hardware.CallPlatform
import com.example.hardware.CallbackOrigin
import com.example.hardware.WatchCallBridgeController
import com.example.navigation.MapNavigationEngine
import com.example.ui.components.formatDuration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class BeoiWatchLogicTest {

  @Before
  fun resetState() {
    WatchCallBridgeController.resetToIdle()
    WatchCallBridgeController.setFallbackMode(false)
  }

  @Test
  fun formatDuration_formatsMinutesAndSeconds() {
    assertEquals("00:00", formatDuration(0L))
    assertEquals("00:09", formatDuration(9L))
    assertEquals("01:05", formatDuration(65L))
    assertEquals("12:34", formatDuration(754L))
  }

  @Test
  fun fallbackMode_blocksFakeAnswerTransition() {
    WatchCallBridgeController.startPreviewCall(
      platform = CallPlatform.ZALO,
      callerName = "Anh Tuấn",
      fallbackMode = true,
      avatarUri = null,
    )
    WatchCallBridgeController.answerFromPhoneUi()

    val state = WatchCallBridgeController.callSession.value
    assertEquals(CallPhase.INCOMING, state.phase)
    assertTrue(state.fallbackMode)
    assertEquals(CallbackOrigin.NONE, state.callbackOrigin)
  }

  @Test
  fun previewCall_answersAndTicksDuration() {
    WatchCallBridgeController.startPreviewCall(
      platform = CallPlatform.MESSENGER,
      callerName = "Lan Phương",
      fallbackMode = false,
      avatarUri = null,
    )
    WatchCallBridgeController.answerFromPhoneUi()
    WatchCallBridgeController.tickDuration()
    WatchCallBridgeController.tickDuration()

    val state = WatchCallBridgeController.callSession.value
    assertEquals(CallPhase.ACTIVE, state.phase)
    assertFalse(state.isRealTelecomCall)
    assertEquals(2L, state.durationSeconds)
    assertEquals(CallbackOrigin.PHONE_UI, state.callbackOrigin)
  }

  @Test
  fun parser_extractsVietnameseZaloCallerAndActions() {
    val parsed = CallNotificationParser.parse(
      packageName = CallPlatform.ZALO.packageName,
      isCategoryCall = true,
      isOngoing = true,
      hasFullScreenIntent = true,
      title = "Nguyễn Minh Anh",
      text = "Cuộc gọi thoại đến",
      bigText = null,
      conversationTitle = null,
      subText = "Zalo",
      actionTitles = listOf("Từ chối", "Trả lời"),
    )
    assertNotNull(parsed)
    assertEquals(CallPlatform.ZALO, parsed!!.platform)
    assertEquals("Nguyễn Minh Anh", parsed.callerName)
    assertEquals(1, parsed.answerActionIndex)
    assertEquals(0, parsed.declineActionIndex)
    assertFalse(parsed.isVideoCall)
  }

  @Test
  fun parser_stripsCallingSuffixForMessengerAndIgnoresMissed() {
    val videoCall = CallNotificationParser.parse(
      packageName = CallPlatform.MESSENGER.packageName,
      isCategoryCall = false,
      isOngoing = true,
      hasFullScreenIntent = false,
      title = "Trần Hoàng Nam đang gọi video cho bạn",
      text = "Incoming video call",
      bigText = null,
      conversationTitle = null,
      subText = null,
      actionTitles = listOf("Decline", "Answer"),
    )
    assertNotNull(videoCall)
    assertEquals("Trần Hoàng Nam", videoCall!!.callerName)
    assertTrue(videoCall.isVideoCall)
    assertEquals(1, videoCall.answerActionIndex)
    assertEquals(0, videoCall.declineActionIndex)

    val missed = CallNotificationParser.parse(
      packageName = CallPlatform.ZALO.packageName,
      isCategoryCall = false,
      isOngoing = false,
      hasFullScreenIntent = false,
      title = "Nguyễn Minh Anh",
      text = "Cuộc gọi nhỡ",
      bigText = null,
      conversationTitle = null,
      subText = null,
      actionTitles = emptyList(),
    )
    assertNull(missed)

    val ignoredApp = CallNotificationParser.parse(
      packageName = "com.example.other",
      isCategoryCall = true,
      isOngoing = true,
      hasFullScreenIntent = true,
      title = "Ai đó",
      text = "Incoming call",
      bigText = null,
      conversationTitle = null,
      subText = null,
      actionTitles = listOf("Answer"),
    )
    assertNull(ignoredApp)
  }

  @Test
  fun navigationEngine_translatesManeuversAndFormatsDistance() {
    assertEquals("Rẽ trái vào Lê Lợi", MapNavigationEngine.translateManeuver("turn", "left", "Lê Lợi"))
    assertEquals("Rẽ phải vào Hai Bà Trưng", MapNavigationEngine.translateManeuver("turn", "right", "Hai Bà Trưng"))
    assertEquals("Bạn đã đến đích", MapNavigationEngine.translateManeuver("arrive", null, ""))
    assertEquals("Đi vào vòng xuyến vào Cách Mạng Tháng 8", MapNavigationEngine.translateManeuver("roundabout", null, "Cách Mạng Tháng 8"))
    assertEquals("350 m", MapNavigationEngine.formatDistance(347.0))
    assertEquals("2.4 km", MapNavigationEngine.formatDistance(2410.0))
    assertEquals("12 phút", MapNavigationEngine.formatEta(720.0))
  }

  @Test
  fun researchMatrix_reportsGt2CustomUiUnsupported() {
    val customUiRow = ResearchData.compatibilityMatrix.first {
      it.feature.contains("tùy chỉnh", ignoreCase = true)
    }
    assertEquals(SupportLevel.UNSUPPORTED, customUiRow.zalo)
    assertEquals(SupportLevel.UNSUPPORTED, customUiRow.messenger)
    assertEquals(SupportLevel.UNSUPPORTED, customUiRow.telecomTest)
  }

  @Test
  fun parseMessage_extractsZaloAndMessengerAndPreservesRemoteInputIndex() {
    val zaloMsg = CallNotificationParser.parseMessage(
      packageName = CallPlatform.ZALO.packageName,
      isGroupSummary = false,
      title = "Zalo",
      text = "Nội dung cũ",
      bigText = null,
      conversationTitle = "Nhóm gia đình",
      messagingSender = "Minh Thư",
      messagingBody = "Tối nay mấy giờ về ăn cơm?",
      actionTitles = listOf("Đã đọc", "Trả lời"),
      remoteInputActionIndex = 1,
    )
    assertNotNull(zaloMsg)
    assertEquals(CallPlatform.ZALO, zaloMsg!!.platform)
    assertEquals("Minh Thư", zaloMsg.senderName)
    assertEquals("Tối nay mấy giờ về ăn cơm?", zaloMsg.messageText)
    assertEquals(listOf("Đã đọc", "Trả lời"), zaloMsg.actionTitles)
    assertEquals(1, zaloMsg.remoteInputActionIndex)

    val messengerMsg = CallNotificationParser.parseMessage(
      packageName = CallPlatform.MESSENGER.packageName,
      isGroupSummary = false,
      title = "Lê Hoàng",
      text = "Họp lúc 3 giờ nhé",
      bigText = "Họp lúc 3 giờ nhé, mang theo tài liệu GT2",
      conversationTitle = null,
      messagingSender = null,
      messagingBody = null,
      actionTitles = listOf("Reply", " "),
      remoteInputActionIndex = 0,
    )
    assertNotNull(messengerMsg)
    assertEquals(CallPlatform.MESSENGER, messengerMsg!!.platform)
    assertEquals("Lê Hoàng", messengerMsg.senderName)
    assertEquals("Họp lúc 3 giờ nhé, mang theo tài liệu GT2", messengerMsg.messageText)
    assertEquals(listOf("Reply"), messengerMsg.actionTitles)
    assertEquals(0, messengerMsg.remoteInputActionIndex)
  }

  @Test
  fun parseMessage_filtersGroupSummaryAndShortSummaryTexts() {
    val groupSummary = CallNotificationParser.parseMessage(
      packageName = CallPlatform.ZALO.packageName,
      isGroupSummary = true,
      title = "Zalo",
      text = "Minh Thư: Xin chào",
      bigText = null,
      conversationTitle = null,
      messagingSender = "Minh Thư",
      messagingBody = "Xin chào",
      actionTitles = emptyList(),
      remoteInputActionIndex = null,
    )
    assertNull(groupSummary)

    val shortSummary = CallNotificationParser.parseMessage(
      packageName = CallPlatform.MESSENGER.packageName,
      isGroupSummary = false,
      title = "Messenger",
      text = "2 tin nhắn mới",
      bigText = null,
      conversationTitle = null,
      messagingSender = null,
      messagingBody = null,
      actionTitles = emptyList(),
      remoteInputActionIndex = null,
    )
    assertNull(shortSummary)

    val chatHeadActive = CallNotificationParser.parseMessage(
      packageName = CallPlatform.MESSENGER.packageName,
      isGroupSummary = false,
      title = "Messenger",
      text = "Bong bóng chat đang bật",
      bigText = null,
      conversationTitle = null,
      messagingSender = null,
      messagingBody = null,
      actionTitles = emptyList(),
      remoteInputActionIndex = null,
    )
    assertNull(chatHeadActive)

    val ignoredPackage = CallNotificationParser.parseMessage(
      packageName = "com.example.unknown",
      isGroupSummary = false,
      title = "Ai đó",
      text = "Xin chào",
      bigText = null,
      conversationTitle = null,
      messagingSender = null,
      messagingBody = null,
      actionTitles = emptyList(),
      remoteInputActionIndex = null,
    )
    assertNull(ignoredPackage)
  }
}

