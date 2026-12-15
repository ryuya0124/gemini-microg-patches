package app.morphe.patches.google.ui

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.instructions
import app.morphe.patcher.extensions.InstructionExtensions.replaceInstruction
import com.android.tools.smali.dexlib2.iface.instruction.TwoRegisterInstruction
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod
import app.morphe.patches.google.common.TargetSpec
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.StringReference

/** Reuse the child fragment only within the same account. Never change the selected account. */
internal fun scopeAvatarFragments(methods: Collection<MutableMethod>, spec: TargetSpec) {
    val targets = methods.filter { it.toString() in spec.methodSignatures }
    check(targets.size == spec.expectedMatches)
    for (method in targets) {
        check(AccessFlags.STATIC.isSet(method.accessFlags) && method.implementation!!.registerCount in 5..6)
        val code = method.instructions.toList()
        val i = code.indices.single {
            ((code[it] as? ReferenceInstruction)?.reference as? StringReference)?.string == spec.anchorStrings.single()
        }
        val lookup = code[i + 1] as FiveRegisterInstruction
        check((code[i] as OneRegisterInstruction).registerA == 1 &&
            lookup.opcode == Opcode.INVOKE_VIRTUAL && lookup.registerCount == 2 &&
            lookup.registerC == 0 && lookup.registerD == 1 &&
            code[i + 2].opcode == Opcode.MOVE_RESULT_OBJECT && code[i + 3].opcode == Opcode.INSTANCE_OF &&
            (code[i + 3] as OneRegisterInstruction).registerA == 2)
        // v2 is dead until the instance-of. p1 is the native local AccountId, never an address or token.
        method.addInstructions(i + 1, """
            invoke-virtual {p1}, Lcom/google/apps/tiktok/account/AccountId;->a()I
            move-result v2
            invoke-static {v2}, Ljava/lang/Integer;->toString(I)Ljava/lang/String;
            move-result-object v2
            invoke-virtual {v1, v2}, Ljava/lang/String;->concat(Ljava/lang/String;)Ljava/lang/String;
            move-result-object v1
        """)
    }
}

/** Use OneGoogle's existing account-scoped backup only for photo requests.
 * The primary loader can fail with IOException, which its MDI-only fallback misses. */
internal fun useAccountPhotoBackup(methods: Collection<MutableMethod>, spec: TargetSpec) {
    val photo = methods.single { it.toString() == spec.value("photoMethod") }
    val code = photo.instructions.toList()
    val read = code.first() as TwoRegisterInstruction
    val call = code[1] as FiveRegisterInstruction
    val backup = spec.value("backup")
    check(read.opcode == Opcode.IGET_OBJECT &&
        (read as ReferenceInstruction).reference.toString() == spec.value("primary") &&
        call.opcode == Opcode.INVOKE_INTERFACE && call.registerCount == 4 &&
        call.registerD == read.registerA && photo.parameterTypes.takeLast(2).map { it.toString() } ==
            listOf("Ljava/lang/String;", "I")) { "Account photo request changed" }
    val fallback = methods.single { method ->
        method.implementation != null && method.instructions.any {
            ((it as? ReferenceInstruction)?.reference as? StringReference)?.string
                ?.startsWith("MDI Profile Sync not available on device.") == true
        }
    }
    check(fallback.instructions.any {
        it.opcode == Opcode.IGET_OBJECT && (it as ReferenceInstruction).reference.toString() == backup
    }) { "Account photo fallback changed" }
    photo.replaceInstruction(0, "iget-object v${read.registerA}, v${read.registerB}, $backup")
}
