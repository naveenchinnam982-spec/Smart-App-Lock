package com.example.data.model

enum class SecurityProfile(val displayName: String, val description: String) {
    PERSONAL("Personal", "Protects finance, gallery, and social media"),
    WORK("Work", "Protects personal chat and entertainment while work apps stay open"),
    NIGHT("Night", "Locks all social, video, and communication apps"),
    MAXIMUM_SECURITY("Maximum Security", "Locks all apps immediately without session bypass");

    companion object {
        fun fromName(name: String?): SecurityProfile {
            return entries.firstOrNull { it.name == name } ?: PERSONAL
        }
    }
}
