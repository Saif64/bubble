package io.github.saif64.bubble.newmessage

import io.github.saif64.bubble.data.Attachment
import io.github.saif64.bubble.sms.Sim
import io.github.saif64.bubble.sms.SmsParts

/** A chosen recipient: a contact's number, or a number typed in. */
data class Recipient(
    val name: String,
    val address: String,
)

/** A contact search result, ready to show: "Mobile · GP". */
data class ContactItem(
    val name: String,
    val number: String,
    val detail: String,
    val photoUri: String? = null,
)

data class NewMessageUiState(
    val recipients: List<Recipient> = emptyList(),
    val contacts: List<ContactItem> = emptyList(),
    /** What the To field searches for, so matches can be highlighted. */
    val query: String = "",
    val sim: Sim? = null,
    val parts: SmsParts? = null,
    val canSend: Boolean = false,
    val attachment: Attachment? = null,
)
