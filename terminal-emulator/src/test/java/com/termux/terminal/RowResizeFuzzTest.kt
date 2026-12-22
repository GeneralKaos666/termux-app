package com.termux.terminal

import org.junit.Test
import java.util.Random

class RowResizeFuzzTest {
    private fun feed(emu: TerminalEmulator, text: String) { val b=text.toByteArray(); emu.append(b,b.size) }
    private fun flat(emu: TerminalEmulator)= emu.screen.getTranscriptTextWithFullLinesJoined().replace("\n","")

    @Test fun rowOnlyPartialLines() {
        val rnd=Random(7)
        for (trial in 0 until 200) {
            var rows=5+rnd.nextInt(25); val cols=30
            val emu=TerminalEmulator(FakeTerminalOutput(), cols, rows, 10, 20, 10000, null)
            val tokens=ArrayList<String>(); var n=0; val ops=ArrayList<String>()
            fun check(tag:String){ val got=flat(emu); for(t in tokens) if(!got.contains(t)) throw AssertionError("trial $trial at $tag missing $t rows=$rows ops=${ops.joinToString("; ")}") }
            repeat(80) {
                when(rnd.nextInt(6)) {
                    0 -> { rows=5+rnd.nextInt(25); ops+="resize $rows"; emu.resize(cols,rows,10,20); check("resize $rows") }
                    1 -> { ops+="newline"; feed(emu,"\r\n"); check("newline") }
                    else -> { val tok="T${n++}Z"; tokens+=tok; ops+="token $tok"; feed(emu,tok); check("token $tok") }
                }
            }
        }
    }

    @Test fun bothLines() {
        val rnd=Random(42)
        for (trial in 0 until 100) {
            var rows=5+rnd.nextInt(25); var cols=20+rnd.nextInt(50)
            val emu=TerminalEmulator(FakeTerminalOutput(), cols, rows, 10, 20, 10000, null)
            val tokens=ArrayList<String>(); var n=0
            fun check(){ val got=flat(emu); for(t in tokens) if(!got.contains(t)) throw AssertionError("trial $trial missing $t rows=$rows cols=$cols") }
            repeat(80) {
                when(rnd.nextInt(6)) {
                    0,3 -> { feed(emu,"\r\n"); check() }
                    1 -> { cols=20+rnd.nextInt(50); emu.resize(cols,rows,10,20); check() }
                    2 -> { rows=5+rnd.nextInt(25); cols=20+rnd.nextInt(50); emu.resize(cols,rows,10,20); check() }
                    else -> { val tok="T${n++}Z"; tokens+=tok; val pad="a".repeat(rnd.nextInt(30)); feed(emu,tok+pad+"\r\n"); check() }
                }
            }
        }
    }

    @Test fun colOnlyLines() {
        val rnd=Random(42)
        for (trial in 0 until 100) {
            var rows=5+rnd.nextInt(25); var cols=20+rnd.nextInt(50)
            val emu=TerminalEmulator(FakeTerminalOutput(), cols, rows, 10, 20, 10000, null)
            val tokens=ArrayList<String>(); var n=0; val ops=ArrayList<String>()
            fun check(tag:String){ val got=flat(emu); for(t in tokens) if(!got.contains(t)) throw AssertionError("trial $trial at $tag missing $t cols=$cols ops=${ops.joinToString("; ")}") }
            repeat(80) {
                when(rnd.nextInt(6)) {
                    0,2,3 -> { ops+="newline"; feed(emu,"\r\n"); check("newline") }
                    1 -> { cols=20+rnd.nextInt(50); ops+="resize $cols"; emu.resize(cols,rows,10,20); check("resize $cols") }
                    else -> { val tok="T${n++}Z"; tokens+=tok; val pad="a".repeat(rnd.nextInt(30)); ops+="line $tok+${pad.length}"; feed(emu,tok+pad+"\r\n"); check("line $tok") }
                }
            }
        }
    }
}
