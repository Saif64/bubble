package io.github.saif64.bubble.smart

import io.github.saif64.bubble.smart.MoneyDirection.In
import io.github.saif64.bubble.smart.MoneyDirection.Out
import io.github.saif64.bubble.smart.SmartCategory.Bills
import io.github.saif64.bubble.smart.SmartCategory.Deliveries
import io.github.saif64.bubble.smart.SmartCategory.People
import io.github.saif64.bubble.smart.SmartCategory.Promos
import io.github.saif64.bubble.smart.SmartCategory.Unknown
import io.github.saif64.bubble.smart.SmartCategory.Updates
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Anonymised, real-format SMS (spec §10). Numbers, names and IDs are made up; layouts follow what
 * bKash, Nagad, Rocket, banks, OTP services and operators send in English and Bangla.
 */
class SmartClassifierTest {
    private class Sample(
        val sender: String,
        val body: String,
        val expected: SmartResult,
        val known: Boolean = false,
        val outgoing: Boolean = false,
    )

    private fun code(c: String) = SmartResult(SmartCategory.Codes, code = c)

    private fun money(
        minor: Long?,
        direction: MoneyDirection?,
    ) = SmartResult(SmartCategory.Money, amountMinor = minor, direction = direction)

    private val corpus =
        listOf(
            // Codes
            Sample("Google", "G-482913 is your Google verification code.", code("482913")),
            Sample("FACEBOOK", "735102 is your Facebook confirmation code", code("735102")),
            Sample(
                "bKash",
                "Your bKash verification code is 551820. It will expire in 2 minutes. Never share your code or PIN with anyone.",
                code("551820"),
            ),
            Sample("NAGAD", "Your Nagad OTP is 4417. Do not share this OTP with anyone.", code("4417")),
            Sample("bKash", "আপনার বিকাশ ভেরিফিকেশন কোড ৭৩৯২০১। এই কোড কাউকে দেবেন না।", code("739201")),
            Sample("NAGAD", "নগদ ওটিপি: ৮৮২১, মেয়াদ ৫ মিনিট।", code("8821")),
            Sample("DBBL", "Your OTP for NexusPay transaction of BDT 1,500.00 is 902714. Valid for 3 minutes.", code("902714")),
            Sample(
                "Telegram",
                "Telegram code 51034. Do not give this code to anyone, even if they say they are from Telegram!",
                code("51034"),
            ),
            Sample("Daraz", "Your Daraz verification code is 6604. Please don't share it with anyone.", code("6604")),
            Sample("Pathao", "Your Pathao delivery code is 2281. Share it with the rider only after you get your parcel.", code("2281")),
            Sample("Microsoft", "Use 418 207 as Microsoft account security code", code("418207")),
            Sample("+8809600000001", "Your login PIN is 7294. Valid for 5 minutes.", code("7294")),
            Sample("01700000009", "Your OTP is ৪৫৬৭৮৯", code("456789")),
            Sample("Uber", "Uber: 3157. Do not share this with anyone. Valid for 10 minutes.", code("3157")),
            // Money: bKash, Nagad, Rocket, banks, English and Bangla
            Sample(
                "bKash",
                "Cash In Tk 1,000.00 from 01XXXXXXXXX successful. Fee Tk 0.00. Balance Tk 1,250.50. TrxID BFK7Q2XW1P at 06/12/2026 10:15",
                money(100000, In),
            ),
            Sample(
                "bKash",
                "Send Money Tk 500.00 to 01XXXXXXXXX successful. Ref Rent. Fee Tk 5.00. Balance Tk 745.50. TrxID BFL2M9RT4Q at 06/12/2026 18:42",
                money(50000, Out),
            ),
            Sample(
                "bKash",
                "You have received Tk 2,500.00 from 01XXXXXXXXX. Ref Eid. Fee Tk 0.00. Balance Tk 3,245.50. TrxID BFM8N3PZ7K at 07/12/2026 09:03",
                money(250000, In),
            ),
            Sample(
                "bKash",
                "Payment Tk 1,250.00 to Shwapno successful. Fee Tk 0.00. Balance Tk 1,995.50. TrxID BFN4C6VD2H at 07/12/2026 13:20",
                money(125000, Out),
            ),
            Sample(
                "bKash",
                "Cash Out Tk 1,00,000.00 to 01XXXXXXXXX successful. Fee Tk 1,850.00. Balance Tk 12,40,500.75. TrxID BFP1Z8KQ5S at 08/12/2026 11:00",
                money(10000000, Out),
            ),
            Sample(
                "NAGAD",
                "Money Received.\nAmount: Tk 500.00\nSender: 01XXXXXXXXX\nRef: N/A\nTxnID: 73KD9QX2\nBalance: Tk 820.50\n06/12/2026 21:10",
                money(50000, In),
            ),
            Sample(
                "NAGAD",
                "Cash Out Successful.\nAmount: Tk 2,000.00\nFee: Tk 25.00\nBalance: Tk 1,300.00\nTxnID: 74LM2PW8\n07/12/2026 16:45",
                money(200000, Out),
            ),
            Sample(
                "16216",
                "Tk 1,500.00 Cash-In from A/C: 017XXXXXXXX successful. Fee: Tk 0.00. A/C Balance: Tk 2,100.00. TxnId: 2459187634. Date: 06-DEC-26 10:30 am.",
                money(150000, In),
            ),
            Sample(
                "City Bank",
                "Dear Customer, your A/C XXXX7781 has been credited with BDT 45,000.00 on 06-12-2026 (Salary). Available Balance BDT 52,310.40.",
                money(4500000, In),
            ),
            Sample(
                "BRAC BANK",
                "Purchase of BDT 3,450.00 at DARAZ BD on card ending 1234 on 07-DEC-26. Avl Bal BDT 21,200.00.",
                money(345000, Out),
            ),
            Sample(
                "EBL",
                "BDT 12,000.00 debited from A/C **3456 by ATM withdrawal on 08/12/2026. Bal BDT 8,000.00",
                money(1200000, Out),
            ),
            Sample(
                "bKash",
                "আপনি ০১৭XXXXXXXX নম্বর থেকে ৳১,০০০.০০ পেয়েছেন। ফি ৳০.০০। ব্যালেন্স ৳১,২৫০.০০। TrxID BFQ3D5LM8N সময় ০৬/১২/২০২৬ ১০:১৫",
                money(100000, In),
            ),
            Sample(
                "NAGAD",
                "সেন্ড মানি সফল। পরিমাণ: ৫০০ টাকা। ফি: ০ টাকা। ব্যালেন্স: ১,২০০.৫০ টাকা। TxnID: 75QW3ER9",
                money(50000, Out),
            ),
            Sample("Rocket", "ক্যাশ আউট ২,০০০.০০ টাকা সফল হয়েছে। ফি ৩৭.০০ টাকা। ব্যালেন্স ৫০০.০০ টাকা।", money(200000, Out)),
            Sample(
                "bKash",
                "Your bKash PIN has been changed successfully. If you did not do this, call 16247.",
                money(null, null),
            ),
            Sample("Upay", "Your Upay account has been verified. Thank you for staying with Upay.", money(null, null)),
            // Promos, including offers from money senders
            Sample(
                "bKash",
                "Add Money from any bank card and get 10% cashback up to Tk 50! Offer valid till 31 Dec. Dial *247#",
                SmartResult(Promos),
            ),
            Sample("NAGAD", "নগদ-এ রিচার্জ করুন আর পান ১০% বোনাস! অফার চলবে ৩১ ডিসেম্বর পর্যন্ত।", SmartResult(Promos)),
            Sample("GP", "Get 25GB internet at Tk 299 for 30 days! Dial *121*3011# to buy now.", SmartResult(Promos)),
            Sample("Robi", "মাত্র ৯৯ টাকায় ১০ জিবি ইন্টারনেট! ডায়াল করুন *১২৩*৯৯#", SmartResult(Promos)),
            Sample("Daraz", "11.12 Sale is LIVE! Use promo code 1212 to get Tk 150 off.", SmartResult(Promos)),
            Sample("Shwapno", "Shop above Tk 1000 and win a gift voucher! Offer till 15 Dec.", SmartResult(Promos)),
            Sample("26969", "Congratulations! You have won a free 1GB pack. Reply STOP to unsubscribe.", SmartResult(Promos)),
            // Unknown and People
            Sample("01700000001", "Bhai, ami station e achi. Tumi koi?", SmartResult(Unknown)),
            // Businesses without an offer are never promos
            Sample("2777", "Your complaint has been registered. Thank you.", SmartResult(Updates)),
            Sample("DESCO", "Your electricity bill for November is BDT 2,340. Last date of payment 20 Dec 2026.", SmartResult(Bills)),
            Sample("GP", "Your internet pack expires tomorrow. Dial *121# for details.", SmartResult(Bills)),
            Sample("Grameenphone", "Recharge of Tk 100.00 successful. Your new balance is Tk 112.50.", SmartResult(Bills)),
            Sample("Steadfast", "Your parcel is out for delivery today. Rider: 01712345678.", SmartResult(Deliveries)),
            Sample("PATHAO", "Your parcel #PX123 will be delivered today by Karim, 01712345678.", SmartResult(Deliveries)),
            Sample("REDX", "Dear customer, your parcel from Daraz has arrived at Mirpur hub.", SmartResult(Deliveries)),
            Sample("Daraz", "আপনার পার্সেলটি আজ ডেলিভারি করা হবে।", SmartResult(Deliveries)),
            Sample("01700000011", "Sir apnar parcel niye gate e achi", SmartResult(Deliveries)),
            Sample("01700000012", "parcel ta niye asho", SmartResult(People), known = true),
            Sample("SquareHosp", "Your appointment with Dr. Rahman is confirmed for tomorrow 5:30 PM, serial 12.", SmartResult(Updates)),
            Sample("BDRailway", "Ticket confirmed. Train: Subarna Express, coach KA, seat 21. Journey 18 Dec.", SmartResult(Updates)),
            Sample("PATHAO", "Get 50% off your next ride!", SmartResult(Promos)),
            Sample("Daraz", "Free delivery on your order above Tk 499! Offer ends tonight.", SmartResult(Promos)),
            Sample("01700000002", "Ami 10 minute e ashchi", SmartResult(People), known = true),
            Sample("01700000004", "ok thanks", SmartResult(People), outgoing = true),
            Sample("+8801700000003", "Tk 500 pathiye dilam, check koro", SmartResult(People), known = true),
            Sample("01700000005", "কাল সকাল ১০টায় দেখা হবে", SmartResult(People), known = true),
            // Codes win over People, per the spec's order.
            Sample("01700000006", "Gate code 4821", code("4821"), known = true),
            // Not codes: times, dates, hotlines and promo codes near a keyword.
            Sample("01700000007", "Your PIN expires at 10:30", SmartResult(Unknown)),
            Sample("01700000008", "Promo code valid until 2026-12-31", SmartResult(Unknown)),
            Sample("01700000010", "Lost your PIN? Call 16247 or visit an agent.", SmartResult(Unknown)),
        )

    @Test fun corpus() {
        val wrong =
            corpus.mapNotNull { s ->
                val actual = SmartClassifier.classify(s.sender, s.body, s.known, s.outgoing)
                "${s.body}\n  expected ${s.expected}\n  actual   $actual".takeIf { actual != s.expected }
            }
        assertEquals(wrong.joinToString("\n"), 0, wrong.size)
    }

    @Test fun hugeBody_isFast() {
        val body = "code " + "1,2".repeat(20_000) + " Tk " + " ".repeat(20_000)
        val start = System.nanoTime()
        SmartClassifier.classify("bKash", body, isKnownContact = false, hasOutgoing = false)
        assertTrue((System.nanoTime() - start) / 1_000_000 < 2_000)
    }

    @Test
    fun cleanUp_takesUsedCodesAndOffers_andNothingStillNeeded() {
        // Only Codes and Promos are ever read for deleting.
        fun clutter(
            sender: String,
            body: String,
        ) = SmartClassifier.classify(sender, body, isKnownContact = false, hasOutgoing = false).category.let {
            it in listOf(SmartCategory.Codes, Promos) && SmartClassifier.isClutter(it, sender, body)
        }
        listOf(
            "SHOHOZ" to "Your ticket is confirmed: Dhaka to Sylhet, 10 Jan 2027 10:30 PM, Coach 5021, seat B3. PNR 8XK2QF. Call 16374",
            "BRAC BANK" to
                "BDT 12,500.00 debited from A/C 1234***7890 for loan EMI. Never share OTP or PIN. For any query please call at 16221.",
            "BDTICKETS" to "Your ticket is confirmed: Dhaka to Sylhet, 10 Jan 2027. Fare Tk 1800, Discount Tk 100. PNR 8XK2QF.",
            "CITYBANK" to "Statement of card 4412***1234: Total due BDT 12,500.00, due date 10 Jan 2027. Pay by bKash & enjoy 5% cashback.",
            "LABAID" to "Your appointment with Dr. Karim is confirmed for 10 Jan 2027. Follow-up visit within 30 days is free.",
            "ShohozBD" to "আপনার টিকেট কনফার্ম হয়েছে। ঢাকা-সিলেট, ১০ জানুয়ারি ২০২৭, সিট B3। ভাড়া ৮৫০ টাকা, ছাড় ৫০ টাকা।",
        ).forEach { (sender, body) -> assertFalse(body, clutter(sender, body)) }
        listOf(
            "bKash" to "Your bKash OTP is 482913. Never share your OTP or PIN with anyone.",
            "BRAC BANK" to "Your One Time Password is 482913. It is valid for 3 minutes.",
            "GOOGLE" to "G-482913 is your Google verification code.",
            "APEX" to "Flat 50% OFF on selected shoes till Friday. Visit your nearest Apex store.",
            "Lotto" to "Buy 1 Get 1 on all sneakers till 31 Dec!",
            "Aarong" to "Eid offer: 20% discount on all panjabis till Friday.",
        ).forEach { (sender, body) -> assertTrue(body, clutter(sender, body)) }
    }
}
