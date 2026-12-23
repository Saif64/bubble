package io.github.saif64.bubble.inbox

import io.github.saif64.bubble.smart.SmartCategory
import io.github.saif64.bubble.testing.FakeContacts
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Who is in People and who is in Unknown (v2.9), from the texts and contacts to the tabs. */
@RunWith(RobolectricTestRunner::class)
class UnknownTabTest : InboxModelTest() {
    private val contacts = FakeContacts.install()
    private val rafi = "01711000001"
    private val rider = "01711000002"
    private val advert = "+8809638009009"

    init {
        contacts.names[rafi] = "Rafi"
        store.sms(rafi, "Kobe asba", 1_000)
        store.sms(rider, "Bhai, ami niche", 2_000)
        store.sms(rider, "Ashchi", 3_000, sent = true)
        store.sms(advert, "Eid style starts here", 4_000, read = false)
    }

    private fun Home.names(tab: InboxTab) = tabs.groups[tab].orEmpty().flatMap { g -> g.rows.map { it.item.title } }

    /** Waits for the two tabs to hold these chats, and checks they stay so. */
    private fun InboxViewModel.holds(
        people: List<String>,
        unknown: List<String>,
    ) {
        fun shown() = state.value.home?.let { it.names(InboxTab.People) to it.names(InboxTab.Unknown) }
        val until = System.currentTimeMillis() + 10_000
        while (shown() != people to unknown && System.currentTimeMillis() < until) idle(20)
        idle(300)
        assertEquals(people to unknown, shown())
    }

    @Test
    fun onlySavedNumbersAreInPeople_answeredOrNot() {
        val vm = inbox()
        vm.holds(people = listOf("Rafi"), unknown = listOf(advert, rider))
        assertEquals(
            0 to 1,
            vm.state.value.home!!
                .tabs.unread
                .let { it[InboxTab.People] to it[InboxTab.Unknown] },
        )
        // For you still shows the new text.
        assertEquals(
            listOf(advert),
            vm.state.value.home!!
                .stack
                .map { it.item.title },
        )
    }

    @Test
    fun savingANumberMovesItToPeople_andDeletingTheContactMovesItBack() {
        val vm = inbox()
        vm.holds(people = listOf("Rafi"), unknown = listOf(advert, rider))
        contacts.names[rider] = "Rider Kamal"
        contacts.names -= rafi
        graph.contacts.clear()
        vm.holds(people = listOf("Rider Kamal"), unknown = listOf(advert, rafi))
    }

    @Test
    fun seeAllAndTheFilterMenuAgreeWithTheTabs() {
        val vm = inbox()
        vm.holds(people = listOf("Rafi"), unknown = listOf(advert, rider))
        val counts =
            vm.state.value.filters
                .associate { it.key to it.count }
        assertEquals(1 to 2, counts[SmartCategory.People.name] to counts[SmartCategory.Unknown.name])
        for ((filter, chats) in listOf(HomeSection.People.filter to listOf("Rafi"), SmartCategory.Unknown.name to listOf(advert, rider))) {
            vm.onEvent(InboxEvent.PickFilter(filter))
            val until = System.currentTimeMillis() + 10_000
            while (vm.state.value.filter != filter && System.currentTimeMillis() < until) idle(20)
            assertEquals(
                chats,
                vm.state.value.conversations
                    .map { it.title },
            )
        }
    }

    @Test
    fun aNumberMovedToPeopleStaysThere_andTheSwitchPutsEveryoneBack() {
        val vm = inbox()
        vm.holds(people = listOf("Rafi"), unknown = listOf(advert, rider))
        vm.onEvent(InboxEvent.AskMove(store.thread(rider)))
        vm.onEvent(InboxEvent.Move(SmartCategory.People))
        vm.holds(people = listOf(rider, "Rafi"), unknown = listOf(advert))
        io { graph.settings.update { it.copy(smartUnknown = false) } }
        vm.holds(people = listOf(advert, rider, "Rafi"), unknown = emptyList())
    }
}
