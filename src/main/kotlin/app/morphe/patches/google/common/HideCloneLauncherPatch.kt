package app.morphe.patches.google.common

import app.morphe.patcher.patch.rawResourcePatch

val hideCloneLauncherPatch = rawResourcePatch(
    name = "Hide Google clone from launcher",
    description = "Keep the Gemini shortcut and remove the extra Google (Morphe) launcher entry.",
    default = false
) {
    compatibleWith(*VersionHookRegistry.compatibility("com.google.android.googlequicksearchbox"))
    execute {
        VersionHookRegistry.requireProfile(packageMetadata)
        editManifest { manifest ->
            for (filter in manifest.elements("intent-filter")) {
                if (filter.children("action").none { it.android("name") == "android.intent.action.MAIN" }) continue
                filter.children("category").filter { it.android("name") == "android.intent.category.LAUNCHER" }
                    .forEach { it.remove() }
            }
        }
    }
}
