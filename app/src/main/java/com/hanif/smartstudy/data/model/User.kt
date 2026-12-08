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
    fun isLoggedIn() = !phone.isNullOrEmpty()
    fun displayName() = if (!name.isNullOrBlank()) name else "ব্যবহারকারী"

    companion object {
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
