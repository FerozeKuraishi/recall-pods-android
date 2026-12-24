package app.recall.pods

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import java.io.File

class ArchitectureTest {

    private val allowed: Map<String, Set<String>> = mapOf(
        "model"  to emptySet(),
        "policy" to emptySet(),
        "feed"   to setOf("policy", "model"),
        "diag"   to setOf("feed", "policy", "model"),
        "data"   to setOf("diag", "feed", "policy", "model"),
        "ai"     to setOf("data", "diag", "feed", "policy", "model"),
        "play"   to setOf("data", "diag", "feed", "policy", "model"),
        "work"   to setOf("ai", "data", "diag", "feed", "policy", "model"),
        "ui"     to setOf("work", "play", "ai", "data", "diag", "feed", "policy", "model"),
    )

    private val podsDir = File("src/main/java/app/recall/pods")
    private val pattern = Regex("""app\.recall\.pods\.([a-z]+)\.""")

    @Test
    fun packagesOnlyUseTheLayersBelowThem() {
        val violations = sortedSetOf<String>()
        for (pkg in allowed.keys) {
            val dir = File(podsDir, pkg)
            if (!dir.isDirectory) continue
            val files = dir.listFiles { f -> f.isFile && f.name.endsWith(".kt") } ?: continue
            for (file in files) {
                for (line in file.readLines()) {
                    if (line.startsWith("package ")) continue
                    val used = pattern.findAll(line).map { it.groupValues[1] }.toSet()
                    for (dep in used) {
                        if (dep != pkg && dep !in allowed[pkg]!!) {
                            violations.add("$pkg/${file.name} uses $dep")
                        }
                    }
                }
            }
        }
        assertEquals(emptyList<String>(), violations.toList())
    }

    @Test
    fun everyPackageHasARule() {
        val folders = podsDir.listFiles { f -> f.isDirectory }
            ?.map { it.name }
            ?.toSet()
            ?: emptySet()
        assertEquals(allowed.keys, folders)
    }

    @Test
    fun theRulesHaveNoLoops() {
        for (pkg in allowed.keys) {
            val reached = mutableSetOf<String>()
            var next = allowed.getValue(pkg)
            while (next.isNotEmpty()) {
                reached += next
                next = next.flatMap { allowed.getValue(it) }.toSet() - reached
            }
            assertFalse("$pkg leads back to itself", pkg in reached)
        }
    }
}
