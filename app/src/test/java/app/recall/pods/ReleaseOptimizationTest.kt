package app.recall.pods

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Release builds must ship shrunk and obfuscated DEX code without breaking runtime reflection or AppLogs frames. */
class ReleaseOptimizationTest {
    private fun findFile(modulePath: String, repoPath: String): File =
        listOf(File(modulePath), File(repoPath)).firstOrNull { it.isFile } ?: File(modulePath)

    @Test fun `release build enables R8 shrinking and obfuscation`() {
        val gradle = findFile("build.gradle.kts", "app/build.gradle.kts").readText()
        val releaseBlock = gradle.substringAfter("release {", missingDelimiterValue = "")
            .substringBefore("debug {", missingDelimiterValue = "")
        assertTrue("Expected release block to enable isMinifyEnabled = true", releaseBlock.contains(Regex("""isMinifyEnabled\s*=\s*true""")))
        assertTrue("Expected release block to enable isShrinkResources = true", releaseBlock.contains(Regex("""isShrinkResources\s*=\s*true""")))
        assertTrue("Expected release block to reference proguard-rules.pro", releaseBlock.contains("proguard-rules.pro"))
    }

    @Test fun `proguard rules protect LiteRT-LM, ML Kit and AppLogs stack frames`() {
        val file = findFile("proguard-rules.pro", "app/proguard-rules.pro")
        assertTrue("Expected proguard-rules.pro to exist at ${file.path}", file.isFile)
        val rules = file.readText()
        assertTrue("Expected keep rule for LiteRT-LM", rules.contains("com.google.ai.edge.litertlm.**"))
        assertTrue("Expected keep rule for ML Kit GenAI", rules.contains("com.google.mlkit.genai.**"))
        assertTrue("Expected keep rule for ML Kit ComponentRegistrar", rules.contains("com.google.firebase.components.ComponentRegistrar"))
        assertTrue("Expected ComponentRegistrar constructor to be kept for R8 full mode", rules.contains("<init>()"))
        assertTrue("Expected SourceFile attribute to be kept", rules.contains("SourceFile"))
        assertTrue("Expected LineNumberTable attribute to be kept", rules.contains("LineNumberTable"))
        assertFalse("Must not use -repackageclasses so AppLogs.safeFrames keeps app.recall.pods frames", rules.contains("-repackageclasses"))
    }
}
