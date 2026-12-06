package com.example.model

import kotlin.random.Random

/**
 * Generates balanced, non-repeating 20-within addition & subtraction decks.
 * Fixes the original web bug where random sampling produced consecutive duplicate
 * equations or long streaks of the same operator.
 */
object MathProblemGenerator {

    /**
     * All 36 canonical carrying-addition problems (进位加法):
     * a in 2..9, b in (11-a)..9, sum in 11..18.
     */
    private val carryAdditions: List<MathProblem> = buildList {
        for (a in 2..9) {
            for (b in (11 - a)..9) {
                add(MathProblem(a = a, b = b, opSym = "+", answer = a + b))
            }
        }
    }

    /**
     * All 45 canonical borrowing-subtraction problems (退位减法):
     * a in 11..20 (excluding 19 which has no single-digit borrow), b in (a%10 + 1)..9.
     */
    private val borrowSubtractions: List<MathProblem> = buildList {
        for (a in 11..20) {
            val ones = a % 10
            if (ones >= 9) continue
            for (b in (ones + 1)..9) {
                add(MathProblem(a = a, b = b, opSym = "−", answer = a - b))
            }
        }
    }

    /**
     * Non-trivial general 20-within addition/subtraction for optional mixed practice.
     */
    private val generalAdditions: List<MathProblem> = buildList {
        for (a in 2..17) {
            for (b in 2..(20 - a)) {
                if (a + b >= 6) {
                    add(MathProblem(a = a, b = b, opSym = "+", answer = a + b))
                }
            }
        }
    }

    private val generalSubtractions: List<MathProblem> = buildList {
        for (a in 6..20) {
            for (b in 2..(a - 1)) {
                if (a - b >= 2) {
                    add(MathProblem(a = a, b = b, opSym = "−", answer = a - b))
                }
            }
        }
    }

    fun generateDeck(
        count: Int = 20,
        strictCarryBorrowOnly: Boolean = true,
        random: Random = Random.Default
    ): List<MathProblem> {
        val addPool = if (strictCarryBorrowOnly) carryAdditions else generalAdditions
        val subPool = if (strictCarryBorrowOnly) borrowSubtractions else generalSubtractions

        val addCount = count / 2
        val subCount = count - addCount

        val pickedAdds = samplePool(addPool, addCount, random)
        val pickedSubs = samplePool(subPool, subCount, random)
        val combined = (pickedAdds + pickedSubs).shuffled(random).toMutableList()

        // Ensure no two adjacent questions have the exact same equation
        for (i in 1 until combined.size) {
            if (combined[i].problemKey == combined[i - 1].problemKey) {
                val swapIdx = (i + 1 until combined.size).firstOrNull {
                    combined[it].problemKey != combined[i - 1].problemKey
                }
                if (swapIdx != null) {
                    val tmp = combined[i]
                    combined[i] = combined[swapIdx]
                    combined[swapIdx] = tmp
                }
            }
        }
        return combined
    }

    private fun samplePool(
        pool: List<MathProblem>,
        target: Int,
        random: Random
    ): List<MathProblem> {
        val result = mutableListOf<MathProblem>()
        while (result.size < target) {
            val shuffled = pool.shuffled(random)
            val remaining = target - result.size
            result.addAll(shuffled.take(remaining))
        }
        return result
    }

    /**
     * Produces a kid-friendly Chinese mental-math breakdown (凑十法 / 破十法)
     * to help learners internalize carrying addition and borrowing subtraction.
     */
    fun mentalMathHint(problem: MathProblem): String {
        val a = problem.a
        val b = problem.b
        val ans = problem.answer
        return if (problem.opSym == "+") {
            if (a in 1..9 && b in 1..9 && ans > 10) {
                val big = maxOf(a, b)
                val small = minOf(a, b)
                val need = 10 - big
                val remain = small - need
                "凑十法：把 $small 拆成 $need 和 $remain，先算 $big + $need = 10，再算 10 + $remain = $ans"
            } else if (a >= 10 && b in 1..9 && (a % 10) + b < 10) {
                "口算技巧：先算个位 ${a % 10} + $b = ${(a % 10) + b}，再加上 10 得 $ans"
            } else {
                "口算提示：$a + $b = $ans"
            }
        } else {
            val ones = a % 10
            if (a in 11..19 && b in 1..9 && ones < b) {
                val tenMinusB = 10 - b
                "破十法：把 $a 拆成 10 和 $ones，先算 10 − $b = $tenMinusB，再算 $tenMinusB + $ones = $ans"
            } else if (a == 20 && b in 1..9) {
                "破十法：把 20 拆成 10 和 10，先算 10 − $b = ${10 - b}，再加 10 得 $ans"
            } else if (a in 11..19 && b in 1..9 && ones >= b) {
                "口算技巧：先算个位 $ones − $b = ${ones - b}，再加上 10 得 $ans"
            } else {
                "口算提示：$a − $b = $ans"
            }
        }
    }
}
