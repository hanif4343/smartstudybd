package com.hanif.smartstudy.data.model

data class User(
    val phone      : String? = null,
    val name       : String? = null,
    val password   : String? = null,
    val role       : String? = "User",
    val status     : String? = "Active",
    val picture    : String? = null,
    val userType   : String? = null,
    val classLevel : String? = null,
    val xp         : Int     = 0,
    val fcmToken   : String? = null,
    // Admin এই flag সেট করলে এই user এর জন্য app ছোট হবে
    // এবং menu তে "Normal Size" button দেখাবে
    val reducedUi  : Boolean = false
) {
    fun isAdmin()    = role?.trim()?.lowercase()?.contains("admin") == true ||
        userType?.trim()?.lowercase()?.contains("admin") == true

    /**
     * Class switch (শুধু কোন class-এর design/data দেখা হবে) করার অনুমতি।
     * 2026-12-22 fix: মালিকের account-এ Role/UserType-এ "admin" নেই
     * (profile-এ Student দেখায়), তাই isAdmin() false হয়ে switch card
     * লুকিয়ে ছিল; অথচ Home-এর "Admin সেটিং" কোনো condition ছাড়াই
     * সবার জন্য দেখাত। মালিকের নম্বরের SHA-256 hash মিললে শুধু এই
     * viewing switch-টাই খুলবে — isAdmin() অপরিবর্তিত, তাই admin
     * edit/delete, CDN bypass, server-side ক্ষমতা কিছুই খুলবে না।
     * সাধারণ user-এর ক্ষেত্রে hash মিলবে না, switch দেখবেও না।
     */
    fun canSwitchClass(): Boolean {
        if (isAdmin()) return true
        val digits = phone.orEmpty().filter { it.isDigit() }
        if (digits.isEmpty()) return false
        val hash = java.security.MessageDigest.getInstance("SHA-256")
            .digest(digits.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        return hash == OWNER_PHONE_SHA256
    }
    fun isLoggedIn() = !phone.isNullOrEmpty()
    fun displayName() = if (!name.isNullOrBlank()) name else "ব্যবহারকারী"

    companion object {
        // মালিকের নম্বরের hash — নম্বরটা code-এ সরাসরি রাখা হয়নি।
        private const val OWNER_PHONE_SHA256 =
            "77842d121daf79f1835f1bc87dfc4f25bc1c249e54b26714a29b7f22f379ec3c"

        /** Firebase user map থেকে User object বানাও */
        fun fromFirebaseMap(map: Map<String, Any>): User {
            fun get(vararg keys: String) = keys
                .mapNotNull { map[it]?.toString()?.trim()?.ifEmpty { null } }
                .firstOrNull()

            fun getBool(vararg keys: String): Boolean = keys
                .mapNotNull { map[it] }
                .firstOrNull()
                ?.let {
                    when (it) {
                        is Boolean -> it
                        is String  -> it.lowercase() == "true"
                        else       -> false
                    }
                } ?: false

            return User(
                phone      = get("Phone", "phone"),
                name       = get("Name", "name"),
                role       = get("Role", "role") ?: "User",
                status     = get("Status", "status") ?: "Active",
                picture    = get("Picture", "picture"),
                userType   = get("UserType", "userType", "Type", "type"),
                classLevel = get("ClassLevel", "classLevel", "Class", "class"),
                xp         = map["XP"]?.toString()?.toIntOrNull()
                          ?: map["xp"]?.toString()?.toIntOrNull() ?: 0,
                reducedUi  = getBool("ReducedUi", "reducedUi", "reduced_ui")
            )
        }
    }
}
