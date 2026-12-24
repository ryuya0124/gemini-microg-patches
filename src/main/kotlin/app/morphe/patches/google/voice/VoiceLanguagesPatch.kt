package app.morphe.patches.google.voice

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.instructions
import app.morphe.patcher.extensions.InstructionExtensions.replaceInstruction
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.classDefByStrings
import com.android.tools.smali.dexlib2.iface.reference.StringReference
import app.morphe.patches.google.common.HookId
import app.morphe.patches.google.common.VersionHookRegistry
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction

/**
 * Gemini listens for its primary language and the further ones of the account's Assistant settings.
 * microG does not provide those, so only one language is understood. This adds the languages from
 * the Google app's voice settings to the finished list, and leaves the stored languages alone.
 */
val voiceLanguagesPatch = bytecodePatch(
    name = "Gemini voice languages",
    description = "Uses your Google voice languages in Gemini and offers device voice input if Google denies a voice search.",
    default = true
) {
    compatibleWith(*VersionHookRegistry.compatibility(
        "com.google.android.googlequicksearchbox", hook = HookId.GEMINI_VOICE_LANGUAGES
    ))
    extendWith(java.util.function.Supplier {
        checkNotNull(VersionHookRegistry::class.java.classLoader.getResourceAsStream("extensions/voice-languages.bin"))
    })
    execute {
        val errorMessage = "TNG:VS Runtime Observer Error: Status: %s Description: %s"
        val observer = classDefByStrings(errorMessage).singleOrNull()
        val failure = observer?.let { mutableClassDefBy(it) }?.methods?.singleOrNull { candidate ->
            candidate.parameterTypes.map { it.toString() } == listOf("Ljava/lang/Throwable;") &&
                candidate.returnType == "V" && candidate.implementation != null &&
                !com.android.tools.smali.dexlib2.AccessFlags.STATIC.isSet(candidate.accessFlags) &&
                candidate.instructions.any { ((it as? ReferenceInstruction)?.reference as? StringReference)?.string == errorMessage }
        }
        val activity = mutableClassDefBy(classDefBy("Lcom/google/android/apps/search/googleapp/activity/GoogleAppActivity;"))
        val resume = activity.methods.singleOrNull { it.name == "onResume" && it.parameterTypes.isEmpty() }
        if (failure != null && resume != null) {
            resume.addInstructions(0, "invoke-static/range {p0 .. p0}, Lapp/geminipatch/extension/DeviceVoiceSearch;->resumed(Landroid/app/Activity;)V")
            failure.addInstructions(0, "invoke-static/range {p1 .. p1}, Lapp/geminipatch/extension/DeviceVoiceSearch;->failed(Ljava/lang/Throwable;)V")
            VersionHookRegistry.logHook(HookId.GEMINI_VOICE_LANGUAGES, "device", "voice search retry installed")
        }
        val spec = VersionHookRegistry.target(HookId.GEMINI_VOICE_LANGUAGES, packageMetadata)
        val method = mutableClassDefBy(classDefBy(requireNotNull(spec.className))).methods.single { spec.matches(it) }
        val instructions = method.instructions.toList()
        val references = instructions.mapNotNull { (it as? ReferenceInstruction)?.reference?.toString() }
        check(spec.anchorStrings.all { it in references }) { "Gemini language list changed" }
        val exits = instructions.indices.filter { instructions[it].opcode == Opcode.RETURN_OBJECT }
        check(exits.size == spec.expectedMatches) { "Expected ${spec.expectedMatches} language results; found ${exits.size}" }
        for (exit in exits.asReversed()) {
            val register = (instructions[exit] as OneRegisterInstruction).registerA
            // Branches to the return must reach the call: replace it, then return the call's result.
            method.replaceInstruction(exit, "invoke-static/range {v$register .. v$register}, " +
                "Lapp/geminipatch/extension/VoiceLanguages;->extend(Ljava/lang/Object;)Ljava/lang/Object;")
            method.addInstructions(exit + 1, """
                move-result-object v$register
                return-object v$register
            """.trimIndent())
        }
        VersionHookRegistry.logHook(HookId.GEMINI_VOICE_LANGUAGES, "profile", "${exits.size} language results extended")
    }
}
