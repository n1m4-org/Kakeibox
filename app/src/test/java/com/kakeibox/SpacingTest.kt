package com.kakeibox

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 余白は 4 の倍数にそろえる（ui/theme/Spacing.kt）。
 * padding・spacedBy・Spacer の高さ／幅に書いた dp を確かめる（アイコンなどの大きさは対象外）。
 */
class SpacingTest {
    private val patterns = listOf(
        Regex("""padding\(([^()]*)\)"""),
        Regex("""spacedBy\(([^()]*)\)"""),
        Regex("""Spacer\((?:Glance)?Modifier\.(?:height|width)\(([^()]*)\)"""),
    )
    private val dp = Regex("""(\d+)\.dp""")

    @Test
    fun spacingIsMultipleOf4() {
        val root = listOf(File("src/main/java"), File("app/src/main/java")).first { it.exists() }
        val problems = root.walk()
            .filter { it.isFile && it.extension == "kt" }
            .flatMap { file ->
                file.readLines().withIndex().flatMap { (i, line) ->
                    patterns.flatMap { p -> p.findAll(line).map { it.groupValues[1] }.toList() }
                        .flatMap { args -> dp.findAll(args).map { it.groupValues[1].toInt() }.toList() }
                        .filter { it % 4 != 0 }
                        .map { "${file.name}:${i + 1} ${it}dp — ${line.trim()}" }
                }
            }
            .toList()
        assertTrue("4 の倍数でない余白:\n" + problems.joinToString("\n"), problems.isEmpty())
    }
}
