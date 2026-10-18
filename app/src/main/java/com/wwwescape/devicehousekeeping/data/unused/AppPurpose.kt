package com.wwwescape.devicehousekeeping.data.unused

/**
 * Kinds of apps people keep for the day they need them. Going unopened for months is normal for
 * these, so it says nothing about whether they're still wanted.
 */
enum class AppPurpose(
    /** Match anywhere in the label or package name; long enough not to appear by accident. */
    private val parts: List<String>,
    /** Match whole words only. */
    private val words: Set<String>,
) {
    /** Removing one of these can lock the user out of other accounts. */
    SIGN_IN(
        parts = listOf(
            "authenticator", "password", "passkey", "bitwarden", "keepass", "lastpass", "dashlane", "yubikey", "yubico",
        ),
        words = setOf("authy", "otp", "totp", "2fa", "mfa", "aegis", "vault", "duo", "duosecurity"),
    ),
    MONEY(
        parts = listOf("bank", "wallet", "insurance", "paypal", "paytm", "phonepe", "mutualfund", "creditcard"),
        words = setOf("pay", "gpay", "upi", "bhim", "tax", "credit", "finance", "invest", "pension", "revolut"),
    ),
    TRAVEL(
        parts = listOf("airline", "airways", "airport", "railway", "irctc", "parking", "passport", "airbnb", "boarding"),
        words = setOf("flight", "flights", "hotel", "hotels", "metro", "trains", "travel", "trip", "taxi", "uber", "lyft", "ola", "tolls", "fastag"),
    ),
    OFFICIAL(
        parts = listOf("digilocker", "aadhaar", "emergency", "hospital", "pharmacy", "ambulance", "firstaid", "first aid", "healthcare"),
        words = setOf("gov", "govt", "sos", "medical", "doctor", "clinic"),
    ),
    DEVICE(
        parts = listOf("smarthome", "smart home", "smartthings", "homeassistant", "home assistant", "printer", "router", "chromecast", "headphone", "earbud"),
        words = setOf("remote", "print", "gopro", "dji", "obd", "tuya", "kasa"),
    ),
    TOOL(
        parts = listOf(
            "calculator", "compass", "flashlight", "translat", "scanner", "filemanager", "file manager", "recorder",
            "converter", "magnifier", "speedtest", "deviceinfo", "device info", "backup", "recovery", "barcode",
            "qrcode", "teamviewer", "anydesk", "downloader", "dictionary", "multimeter",
        ),
        words = setOf("pdf", "zip", "rar", "unzip", "qr", "ruler", "measure", "files", "ssh", "terminal", "vpn"),
    ),
    ;

    companion object {

        private val CAMEL_CASE = Regex("(?<=[a-z])(?=[A-Z])")
        private val SEPARATORS = Regex("[^\\p{L}\\p{N}]+")

        /** Null when nothing about the app suggests it's kept for occasional use. Games never are,
         * whatever they're called ("Bank Heist", "Flight Simulator"). */
        fun of(label: String, packageName: String, isGame: Boolean): AppPurpose? {
            if (isGame) return null
            val names = "$label $packageName"
            val text = names.lowercase()
            val words = names.replace(CAMEL_CASE, " ").lowercase().split(SEPARATORS).toSet()
            return entries.firstOrNull { purpose ->
                purpose.parts.any { it in text } || purpose.words.any { it in words }
            }
        }
    }
}
