package digital.tonima.kairos.core.model

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class MathChallengeGeneratorTest {
    @Test
    fun `generated challenges validate correct and incorrect answers across difficulties`() {
        ChallengeDifficulty.entries.forEach { difficulty ->
            val challenge = MathChallengeGenerator.generate(difficulty, Random(42))
            assertTrue(challenge.question.endsWith("= ?"))
            assertTrue(MathChallengeGenerator.isAnswerCorrect(challenge, "  ${challenge.expectedAnswer} "))
            assertFalse(MathChallengeGenerator.isAnswerCorrect(challenge, "${challenge.expectedAnswer + 1}"))
            assertFalse(MathChallengeGenerator.isAnswerCorrect(challenge, "abc"))
        }
    }
}
