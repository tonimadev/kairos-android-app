package digital.tonima.core.ai.model

/** An image the user attached to a chat message (invitation screenshot, photo of a flyer...). */
class AiAttachment(
    val mimeType: String,
    val bytes: ByteArray,
) {
    override fun equals(other: Any?): Boolean =
        other is AiAttachment && mimeType == other.mimeType && bytes.contentEquals(other.bytes)

    override fun hashCode(): Int = 31 * mimeType.hashCode() + bytes.contentHashCode()

    override fun toString(): String = "AiAttachment(mimeType=$mimeType, size=${bytes.size})"
}
