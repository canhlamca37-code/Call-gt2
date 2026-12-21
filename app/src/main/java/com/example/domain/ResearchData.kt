package com.example.domain

enum class SupportLevel(val label: String) {
  SUPPORTED("Hoạt động"),
  LIMITED("Hạn chế / Phụ thuộc"),
  UNSUPPORTED("Không hỗ trợ"),
}

data class ResearchTopic(
  val id: String,
  val title: String,
  val tag: String,
  val level: SupportLevel,
  val summary: String,
  val technicalPoints: List<String>,
  val recommendation: String,
)

data class CompatibilityMatrixRow(
  val feature: String,
  val zalo: SupportLevel,
  val messenger: SupportLevel,
  val telecomTest: SupportLevel,
  val note: String,
)

object ResearchData {

  val compatibilityMatrix: List<CompatibilityMatrixRow> = listOf(
    CompatibilityMatrixRow(
      feature = "Hiển thị tên người gọi đến trong app",
      zalo = SupportLevel.SUPPORTED,
      messenger = SupportLevel.SUPPORTED,
      telecomTest = SupportLevel.SUPPORTED,
      note = "Đã bật VoipCallNotificationListenerService (lọc riêng Zalo & Messenger) theo yêu cầu để lấy tên người gọi, ảnh đại diện & nút hành động gốc.",
    ),
    CompatibilityMatrixRow(
      feature = "Nhận cuộc gọi trực tiếp trên mặt GT2",
      zalo = SupportLevel.UNSUPPORTED,
      messenger = SupportLevel.LIMITED,
      telecomTest = SupportLevel.SUPPORTED,
      note = "GT2 LiteOS chỉ chuyển tiếp nút Nhận qua giao thức HFP/Telecom. Nếu Zalo/Messenger không báo cuộc gọi qua Telecom, GT2 không có nút Nhận hợp lệ.",
    ),
    CompatibilityMatrixRow(
      feature = "Từ chối cuộc gọi từ đồng hồ",
      zalo = SupportLevel.LIMITED,
      messenger = SupportLevel.LIMITED,
      telecomTest = SupportLevel.SUPPORTED,
      note = "Cuộc gọi Telecom hỗ trợ onReject(). Với Zalo/Messenger phụ thuộc action trong thông báo gốc qua Huawei Health.",
    ),
    CompatibilityMatrixRow(
      feature = "Âm thanh hai chiều qua Bluetooth HFP",
      zalo = SupportLevel.LIMITED,
      messenger = SupportLevel.LIMITED,
      telecomTest = SupportLevel.SUPPORTED,
      note = "Phải bật 'Âm thanh cuộc gọi' của GT2 trong Bluetooth điện thoại. Trên Android 12+, định tuyến bằng setCommunicationDevice().",
    ),
    CompatibilityMatrixRow(
      feature = "Micro & Loa đồng hồ GT2 46mm",
      zalo = SupportLevel.LIMITED,
      messenger = SupportLevel.LIMITED,
      telecomTest = SupportLevel.SUPPORTED,
      note = "GT2 46mm có mic & loa vật lý qua HFP SCO (8kHz/16kHz mSBC). Có thể kiểm thử thực tế tại mục Kiểm thử (C, D, E).",
    ),
    CompatibilityMatrixRow(
      feature = "Đẩy UI cuộc gọi tùy chỉnh (avatar, nút tắt mic)",
      zalo = SupportLevel.UNSUPPORTED,
      messenger = SupportLevel.UNSUPPORTED,
      telecomTest = SupportLevel.UNSUPPORTED,
      note = "Giới hạn firmware Huawei LiteOS trên GT2: không mở SDK bên thứ ba để thay thế màn hình cuộc gọi gốc của đồng hồ.",
    ),
  )

  val topics: List<ResearchTopic> = listOf(
    ResearchTopic(
      id = "hfp_sco",
      title = "Bluetooth HFP & Đường truyền SCO hai chiều",
      tag = "BLUETOOTH CLASSIC",
      level = SupportLevel.SUPPORTED,
      summary = "Huawei Watch GT2 46mm kết nối âm thanh thoại bằng Bluetooth Classic Hands-Free Profile (HFP, UUID 0x111E) thay vì A2DP (chỉ nghe nhạc một chiều).",
      technicalPoints = listOf(
        "HFP thiết lập kênh Synchronous Connection-Oriented (SCO) hỗ trợ CVSD (8 kHz) hoặc mSBC (16 kHz wideband) cho micro và loa hai chiều.",
        "Trên Android 12 (API 31) trở lên, AudioManager.startBluetoothSco() đã lỗi thời và cần chuyển sang AudioManager.setCommunicationDevice().",
        "Ứng dụng thứ ba chỉ có thể yêu cầu định tuyến thoại qua chế độ MODE_IN_COMMUNICATION; hệ thống hoặc ứng dụng gọi (Zalo/Messenger) vẫn giữ quyền ưu tiên cuối cùng.",
        "Nếu tắt mục 'Âm thanh cuộc gọi' (Call audio) trong cài đặt Bluetooth GT2, mọi thử nghiệm micro/loa trên đồng hồ sẽ không có đường truyền SCO.",
      ),
      recommendation = "Vào Cài đặt Bluetooth → Huawei Watch GT2 → bật 'Âm thanh cuộc gọi' và chạy bài kiểm thử C, D, E trong ứng dụng.",
    ),
    ResearchTopic(
      id = "telecom_api",
      title = "Android Telecom API & Self-Managed ConnectionService",
      tag = "PUBLIC ANDROID API",
      level = SupportLevel.SUPPORTED,
      summary = "Android cung cấp TelecomManager và ConnectionService (quyền MANAGE_OWN_CALLS) để ứng dụng VoIP tự quản lý đồng bộ chuông, nhận/từ chối và HFP.",
      technicalPoints = listOf(
        "Khi ứng dụng gọi đăng ký PhoneAccount có CAPABILITY_SELF_MANAGED và gọi addNewIncomingCall(), hệ thống có thể chuyển trạng thái đổ chuông sang thiết bị HFP đã ghép đôi.",
        "Các callback công khai onAnswer(), onReject(), onDisconnect() giúp chứng minh chính xác thao tác bấm nút trên đồng hồ đã tới điện thoại hay chưa.",
        "Call GT2 tích hợp sẵn BeoiConnectionService thực tế để bạn bấm thử trực tiếp với chiếc Huawei Watch GT2 46mm của mình.",
        "Một ứng dụng bên ngoài KHÔNG thể dùng Telecom API để chiếm quyền điều khiển cuộc gọi của Zalo hoặc Facebook Messenger.",
      ),
      recommendation = "Chuyển sang tab 'Cuộc gọi' → bấm 'Gửi cuộc gọi Telecom thật' để kiểm chứng phản hồi từ đồng hồ GT2.",
    ),
    ResearchTopic(
      id = "gt2_liteos",
      title = "Giới hạn Firmware Huawei Watch GT2 46mm (LiteOS)",
      tag = "FIRMWARE REALITY",
      level = SupportLevel.UNSUPPORTED,
      summary = "Watch GT2 46mm chạy hệ điều hành đóng LiteOS của Huawei (không phải Wear OS hay HarmonyOS mới có cửa hàng ứng dụng VoIP mở).",
      technicalPoints = listOf(
        "Phần cứng GT2 46mm có micro + loa tích hợp và hỗ trợ đầy đủ HFP cho cuộc gọi SIM và các cuộc gọi Telecom tương thích.",
        "Firmware gốc KHÔNG hỗ trợ cài đặt giao diện cuộc gọi tùy chỉnh (custom UI có avatar/nút tắt micro/logo Zalo) từ ứng dụng Android bên thứ ba.",
        "Việc cố giả lập giao thức riêng của Huawei Health hoặc can thiệp bộ nhớ đều vi phạm chính sách bảo mật và có thể làm mất kết nối Bluetooth.",
        "Ứng dụng này giữ nguyên Huawei Health hoạt động bình thường, không chiếm quyền hay làm ngắt kết nối hiện có.",
      ),
      recommendation = "Sử dụng màn hình cuộc gọi gốc của GT2 cho âm thanh HFP; dùng giao diện trong app này như bảng điều khiển và trình xem trước.",
    ),
    ResearchTopic(
      id = "zalo_messenger",
      title = "Thực tế tương thích Zalo & Facebook Messenger",
      tag = "VOIP APPS",
      level = SupportLevel.LIMITED,
      summary = "Cả hai ứng dụng đều quản lý tín hiệu cuộc gọi riêng (Signaling + AudioFocus), nên khả năng điều khiển từ đồng hồ GT2 bị giới hạn bởi chính Zalo và Messenger.",
      technicalPoints = listOf(
        "Zalo (com.zing.zalo): nhiều phiên bản không phát đầy đủ chuẩn Telecom HFP; đồng hồ thường chỉ hiển thị thông báo (qua Huawei Health) hoặc im lặng khi gọi thoại.",
        "Facebook Messenger (com.facebook.orca): có hỗ trợ Bluetooth SCO/Telecom ở một số bản build, nhưng nút Nhận trên GT2 có thể không phản hồi hoặc tự ngắt âm thanh về điện thoại.",
        "Cả hai ứng dụng đều không mở API công khai cho phép app bên thứ ba bấm 'Nhận cuộc gọi' thay người dùng.",
        "Giải pháp an toàn khi không có nút Nhận thật: hiển thị hướng dẫn nhận trên điện thoại và chuyển âm thanh sang HFP sau khi nhấc máy.",
      ),
      recommendation = "Khi có cuộc gọi Zalo/Messenger, hãy nhấc máy trên điện thoại và chọn đầu ra âm thanh Bluetooth (GT2) ngay trong màn hình cuộc gọi của ứng dụng đó.",
    ),
    ResearchTopic(
      id = "creator_compliance",
      title = "Quyền Truy cập Thông báo & Bản APK Sideload",
      tag = "POLICY & PRIVACY",
      level = SupportLevel.LIMITED,
      summary = "Theo yêu cầu của bạn, phiên bản này đã tích hợp NotificationListenerService để đọc tên người gọi đến từ riêng Zalo (com.zing.zalo) và Messenger (com.facebook.orca).",
      technicalPoints = listOf(
        "Dịch vụ chỉ lọc thông báo từ Zalo và Facebook Messenger; toàn bộ ứng dụng khác đều bị bỏ qua ngay lập tức.",
        "Không khai báo: BIND_ACCESSIBILITY_SERVICE, READ_CALL_LOG, QUERY_ALL_PACKAGES, SYSTEM_ALERT_WINDOW, ACCESS_BACKGROUND_LOCATION.",
        "Chỉ dùng vị trí foreground (ACCESS_FINE_LOCATION / ACCESS_COARSE_LOCATION) khi bạn mở màn hình Bản đồ chỉ đường.",
        "Lưu ý: Do sử dụng BIND_NOTIFICATION_LISTENER_SERVICE, bản APK này dùng cho cài đặt thủ công (sideload) và không đủ điều kiện đăng lên Google Play Creator Program.",
      ),
      recommendation = "Vào tab Cài đặt → bật quyền 'Truy cập thông báo' cho Call GT2 để app bắt đầu hiển thị tên người gọi Zalo/Messenger.",
    ),
  )
}
