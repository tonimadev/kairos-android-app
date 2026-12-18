package digital.tonima.kairos.core.model

import kotlinx.serialization.Serializable
import kotlin.random.Random

@Serializable
enum class AlarmChallengeType {
    NONE,
    MATH,
    SHAKE,
    QR_OR_NFC,
    ;

    companion object {
        fun fromNameOrNone(name: String?): AlarmChallengeType = entries.firstOrNull { it.name == name } ?: NONE
    }
}

private const val SHAKES_EASY = 8
private const val SHAKES_MEDIUM = 14
private const val SHAKES_HARD = 20

@Serializable
enum class ChallengeDifficulty(val shakesRequired: Int) {
    EASY(SHAKES_EASY),
    MEDIUM(SHAKES_MEDIUM),
    HARD(SHAKES_HARD),
    ;

    companion object {
        fun fromNameOrEasy(name: String?): ChallengeDifficulty = entries.firstOrNull { it.name == name } ?: EASY
    }
}

data class MathChallenge(
    val question: String,
    val expectedAnswer: Int,
)

object MathChallengeGenerator {
    private const val EASY_MIN = 10
    private const val EASY_MAX = 41
    private const val MED_FACTOR_MIN = 3
    private const val MED_FACTOR_MAX = 13
    private const val MED_ADD_MIN = 5
    private const val MED_ADD_MAX = 31
    private const val HARD_A_MIN = 6
    private const val HARD_A_MAX = 16
    private const val HARD_B_MIN = 4
    private const val HARD_B_MAX = 13
    private const val HARD_C_MIN = 10
    private const val HARD_C_MAX = 41
    private const val HARD_D_MIN = 5
    private const val HARD_D_MAX = 26

    fun generate(
        difficulty: ChallengeDifficulty,
        random: Random = Random.Default,
    ): MathChallenge =
        when (difficulty) {
            ChallengeDifficulty.EASY -> {
                val a = random.nextInt(EASY_MIN, EASY_MAX)
                val b = random.nextInt(EASY_MIN, EASY_MAX)
                MathChallenge(question = "$a + $b = ?", expectedAnswer = a + b)
            }
            ChallengeDifficulty.MEDIUM -> {
                val a = random.nextInt(MED_FACTOR_MIN, MED_FACTOR_MAX)
                val b = random.nextInt(MED_FACTOR_MIN, MED_FACTOR_MAX)
                val c = random.nextInt(MED_ADD_MIN, MED_ADD_MAX)
                MathChallenge(question = "$a × $b + $c = ?", expectedAnswer = a * b + c)
            }
            ChallengeDifficulty.HARD -> {
                val a = random.nextInt(HARD_A_MIN, HARD_A_MAX)
                val b = random.nextInt(HARD_B_MIN, HARD_B_MAX)
                val c = random.nextInt(HARD_C_MIN, HARD_C_MAX)
                val d = random.nextInt(HARD_D_MIN, HARD_D_MAX)
                MathChallenge(question = "$a × $b - $c + $d = ?", expectedAnswer = a * b - c + d)
            }
        }

    fun isAnswerCorrect(
        challenge: MathChallenge,
        input: String,
    ): Boolean = input.trim().toIntOrNull() == challenge.expectedAnswer
}
