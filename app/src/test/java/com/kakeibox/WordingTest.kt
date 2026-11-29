package com.kakeibox

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * アプリ内の文言のきまり（docs/文言ガイド.md）を確かめる。
 * コードの文字列リテラルに、不要な修飾語・お詫び・間投詞・曖昧な言い回しが入っていないこと。
 */
class WordingTest {
    private val forbidden = listOf(
        "すぐに", "簡単に", "素早く", "するだけで", "タップするだけ",
        "すみません", "申し訳", "恐れ入", "ございます",
        "！", "あぁ", "えーと",
        "かもしれません", "おすすめします",
    )

    /** Claude への指示文は対象外（アプリの画面には出ない） */
    private val excluded = setOf("ReceiptPrompt.kt")

    private val literal = Regex("\"(?:[^\"\\\\]|\\\\.)*\"")

    @Test
    fun appTextHasNoForbiddenWords() {
        val root = listOf(File("src/main/java"), File("app/src/main/java")).first { it.exists() }
        val problems = root.walk()
            .filter { it.isFile && it.extension == "kt" && it.name !in excluded }
            .flatMap { file ->
                file.readLines().withIndex().flatMap { (i, line) ->
                    if (line.trimStart().startsWith("//") || line.trimStart().startsWith("*")) return@flatMap emptyList()
                    literal.findAll(line).flatMap { m ->
                        forbidden.filter { m.value.contains(it) }.map { "${file.name}:${i + 1} 「$it」 ${m.value}" }
                    }.toList()
                }
            }
            .toList()
        assertTrue("文言ガイドに反する文字列:\n" + problems.joinToString("\n"), problems.isEmpty())
    }
}
