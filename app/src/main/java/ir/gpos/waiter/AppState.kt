package ir.gpos.waiter

/** آیا اپ همین الان روی صفحه است؟ (سرویس پس‌زمینه وقتی روی صفحه‌ایم اعلان تکراری نمی‌دهد.) */
object AppState { @Volatile var foreground = false }
