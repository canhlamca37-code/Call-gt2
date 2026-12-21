package com.example.hardware

import java.util.Locale

data class ParsedVoipNotification(
  val platform: CallPlatform,
  val callerName: String,
  val callTypeLabel: String,
  val isVideoCall: Boolean,
  val isOngoingActive: Boolean,
  val answerActionIndex: Int?,
  val declineActionIndex: Int?,
)

object CallNotificationParser {

  val SUPPORTED_PACKAGES = setOf(
    CallPlatform.ZALO.packageName,
    CallPlatform.MESSENGER.packageName,
  )

  private val CALL_KEYWORDS = listOf(
    "đang gọi cho bạn",
    "đang gọi bạn",
    "đang gọi đến",
    "đang gọi video",
    "đang gọi thoại",
    "đang gọi...",
    "đang gọi",
    "cuộc gọi đến",
    "cuộc gọi thoại",
    "cuộc gọi video",
    "cuộc gọi nhóm",
    "đang trong cuộc gọi",
    "incoming call",
    "incoming voice call",
    "incoming video call",
    "is calling you",
    "is calling",
    "voice call",
    "video call",
    "calling you",
    "calling...",
    "ongoing call",
    "in a call",
    "on a call",
  )

  private val IGNORE_KEYWORDS = listOf(
    "cuộc gọi nhỡ",
    "bạn đã bỏ lỡ",
    "đã bỏ lỡ cuộc gọi",
    "cuộc gọi đã kết thúc",
    "đã kết thúc cuộc gọi",
    "missed call",
    "call ended",
    "you missed a call",
    "no answer",
    "không trả lời",
    "đã từ chối",
    "cuộc gọi đi",
    "bạn đã gọi",
  )

  private val GENERIC_TITLES = setOf(
    "zalo",
    "messenger",
    "facebook messenger",
    "cuộc gọi đến",
    "cuộc gọi thoại",
    "cuộc gọi video",
    "cuộc gọi",
    "incoming call",
    "voice call",
    "video call",
    "call",
    "ongoing call",
  )

  private val ANSWER_ACTION_KEYWORDS = listOf(
    "trả lời",
    "nghe máy",
    "nghe",
    "nhận cuộc gọi",
    "nhận",
    "accept",
    "answer",
    "pick up",
    "join",
    "tham gia",
  )

  private val DECLINE_ACTION_KEYWORDS = listOf(
    "từ chối",
    "cúp máy",
    "kết thúc",
    "gác máy",
    "hủy",
    "decline",
    "reject",
    "hang up",
    "hangup",
    "end call",
    "end",
    "dismiss",
  )

  private val ACTIVE_CALL_KEYWORDS = listOf(
    "đang trong cuộc gọi",
    "chạm để quay lại cuộc gọi",
    "tap to return to call",
    "ongoing call",
    "in a call",
    "on a call",
    "thời lượng",
  )

  private val VIDEO_KEYWORDS = listOf("video", "gọi video", "video call", "cuộc gọi video")

  fun platformForPackage(packageName: String): CallPlatform? = when (packageName) {
    CallPlatform.ZALO.packageName -> CallPlatform.ZALO
    CallPlatform.MESSENGER.packageName -> CallPlatform.MESSENGER
    else -> null
  }

  fun parse(
    packageName: String,
    isCategoryCall: Boolean,
    isOngoing: Boolean,
    hasFullScreenIntent: Boolean,
    title: String?,
    text: String?,
    bigText: String?,
    conversationTitle: String?,
    subText: String?,
    actionTitles: List<String>,
  ): ParsedVoipNotification? {
    val platform = platformForPackage(packageName) ?: return null

    val combinedLower = listOfNotNull(title, text, bigText, conversationTitle, subText)
      .joinToString(" | ")
      .lowercase(Locale.ROOT)

    if (IGNORE_KEYWORDS.any { combinedLower.contains(it) }) return null

    val matchesCallKeyword = CALL_KEYWORDS.any { combinedLower.contains(it) }
    val answerIdx = findActionIndex(actionTitles, ANSWER_ACTION_KEYWORDS)
    val declineIdx = findActionIndex(actionTitles, DECLINE_ACTION_KEYWORDS)
    val hasCallAction = answerIdx != null || declineIdx != null

    val isCall = isCategoryCall || hasFullScreenIntent || matchesCallKeyword || (isOngoing && hasCallAction)
    if (!isCall) return null

    val isVideo = VIDEO_KEYWORDS.any { combinedLower.contains(it) }
    val isActive = ACTIVE_CALL_KEYWORDS.any { combinedLower.contains(it) } && answerIdx == null

    val caller = extractCallerName(
      platform = platform,
      conversationTitle = conversationTitle,
      title = title,
      text = text,
      bigText = bigText,
    )

    val callType = when {
      isActive -> "Đang trong cuộc gọi"
      isVideo -> "Cuộc gọi video"
      else -> "Cuộc gọi thoại"
    }

    return ParsedVoipNotification(
      platform = platform,
      callerName = caller,
      callTypeLabel = callType,
      isVideoCall = isVideo,
      isOngoingActive = isActive,
      answerActionIndex = answerIdx,
      declineActionIndex = declineIdx,
    )
  }

  private fun extractCallerName(
    platform: CallPlatform,
    conversationTitle: String?,
    title: String?,
    text: String?,
    bigText: String?,
  ): String {
    val candidates = listOfNotNull(
      conversationTitle?.trim(),
      title?.trim(),
      text?.trim(),
      bigText?.trim(),
    ).filter { it.isNotEmpty() }

    for (raw in candidates) {
      val cleaned = cleanCallerCandidate(raw)
      if (cleaned.isNotEmpty() && cleaned.lowercase(Locale.ROOT) !in GENERIC_TITLES) {
        return cleaned
      }
    }
    return "Người gọi ${platform.displayName}"
  }

  private fun cleanCallerCandidate(raw: String): String {
    var result = raw.trim()
    val prefixes = listOf(
      "cuộc gọi thoại đến từ ",
      "cuộc gọi video đến từ ",
      "cuộc gọi đến từ ",
      "cuộc gọi thoại từ ",
      "cuộc gọi video từ ",
      "cuộc gọi từ ",
      "incoming voice call from ",
      "incoming video call from ",
      "incoming call from ",
      "voice call from ",
      "video call from ",
      "call from ",
    )
    val suffixes = listOf(
      " đang gọi thoại cho bạn",
      " đang gọi video cho bạn",
      " đang gọi cho bạn",
      " đang gọi bạn",
      " đang gọi đến",
      " đang gọi video",
      " đang gọi thoại",
      " đang gọi...",
      " đang gọi",
      " is calling you",
      " is calling...",
      " is calling",
      " calling you",
      " calling...",
    )

    val lower = result.lowercase(Locale.ROOT)
    for (prefix in prefixes) {
      if (lower.startsWith(prefix)) {
        result = result.substring(prefix.length).trim()
        break
      }
    }
    val lowerAfterPrefix = result.lowercase(Locale.ROOT)
    for (suffix in suffixes) {
      if (lowerAfterPrefix.endsWith(suffix)) {
        result = result.substring(0, result.length - suffix.length).trim()
        break
      }
    }
    return result.trim(':', '-', '—', '·', ' ')
  }

  private fun findActionIndex(titles: List<String>, keywords: List<String>): Int? {
    for ((index, rawTitle) in titles.withIndex()) {
      val lower = rawTitle.lowercase(Locale.ROOT).trim()
      if (keywords.any { lower == it || lower.contains(it) }) {
        return index
      }
    }
    return null
  }

  private val SUMMARY_PATTERNS = listOf(
    "tin nhắn mới",
    "new messages",
    "new message",
    "đang chạy nền",
    "running in background",
    "đang đồng bộ",
    "syncing",
    "chat heads active",
    "bong bóng chat đang bật",
  )

  fun parseMessage(
    packageName: String,
    isGroupSummary: Boolean,
    title: String?,
    text: String?,
    bigText: String?,
    conversationTitle: String?,
    messagingSender: String?,
    messagingBody: String?,
    actionTitles: List<String>,
    remoteInputActionIndex: Int?,
  ): ParsedMessageNotification? {
    val platform = platformForPackage(packageName) ?: return null
    if (isGroupSummary) return null

    val rawBody = listOfNotNull(
      messagingBody?.trim(),
      bigText?.trim(),
      text?.trim(),
    ).firstOrNull { it.isNotEmpty() } ?: return null

    val bodyLower = rawBody.lowercase(Locale.ROOT)
    if (SUMMARY_PATTERNS.any { bodyLower.contains(it) && rawBody.length < 40 }) {
      return null
    }

    val rawSender = listOfNotNull(
      messagingSender?.trim(),
      conversationTitle?.trim(),
      title?.trim(),
    ).firstOrNull { it.isNotEmpty() && it.lowercase(Locale.ROOT) !in GENERIC_TITLES }
      ?: platform.displayName

    return ParsedMessageNotification(
      platform = platform,
      senderName = rawSender,
      messageText = rawBody,
      actionTitles = actionTitles.filter { it.isNotBlank() },
      remoteInputActionIndex = remoteInputActionIndex,
    )
  }
}

data class ParsedMessageNotification(
  val platform: CallPlatform,
  val senderName: String,
  val messageText: String,
  val actionTitles: List<String>,
  val remoteInputActionIndex: Int?,
)

