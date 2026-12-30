"""Fills an emulator's message store with made-up texts: 10,600 SMS, 11,500 text MMS and 619 chats, the shape the
repo's own v2.1 QA notes give for the owner's phone. Every name, number and amount here is invented."""
import random
import sqlite3
import sys
import time

random.seed(7)
db = sqlite3.connect(sys.argv[1])
now = int(time.time() * 1000)
DAY = 86_400_000

print("tables", [r[0] for r in db.execute("select name from sqlite_master where type='table'")])
sms_cols = [r[1] for r in db.execute("pragma table_info(sms)")]
print("sms columns", sms_cols)
print("sms indexes", db.execute("select name, sql from sqlite_master where type='index'").fetchall())

BANKS = ["BRAC BANK", "City Bank", "DBBL", "EBL", "bKash", "NAGAD", "MTB", "UCB"]
SHOPS = ["Daraz", "foodpanda", "Pathao", "SteadFast", "REDX", "Shohoz", "Chaldal", "Rokomari"]
BIZ = ["GP", "Robi", "Banglalink", "DESCO", "Titas", "Shwapno", "Aarong", "Uber", "Google", "Star Tech"]
WORDS = ("ok thanks see you tomorrow at the office please call me when you are free I am on the way what time will you come "
         "send me the file lunch today did you get it happy birthday sure no problem let me check the price of that one").split()
BN = ["ধন্যবাদ ভাই", "কখন আসবেন?", "আমি পৌঁছে গেছি", "কাল দেখা হবে", "টাকা পাঠিয়েছি", "ফোন দিয়েন"]


def person():
    if random.random() < 0.15:
        return random.choice(BN)
    s = " ".join(random.choice(WORDS) for _ in range(random.randint(3, 22)))
    return s + ("?" if random.random() < 0.15 else "")


def bank(i):
    a, b = random.randint(50, 9000), random.randint(1000, 90000)
    t = random.random()
    if t < 0.4:
        return f"BDT {a:,}.00 debited from A/C ***7890 at SHOP {i % 40} on 12-DEC. Available Balance BDT {b:,}.50. TrxID TX{i:07d}"
    if t < 0.6:
        return f"You have received Tk {a:,}.00 from 017{i % 100000000:08d}. Fee Tk 0.00. Balance Tk {b:,}.10. TrxID BK{i:07d} at 12/12/2026 10:20"
    if t < 0.8:
        return f"{100000 + i * 37 % 900000} is your OTP for a purchase of BDT {a}.00. It is valid for 3 minutes. Do not share it."
    return f"Your card statement: total due BDT {a:,}.00, last date of payment 28-Dec-2026. Pay by app to avoid charges."


def shop(i):
    return random.choice([
        f"Your parcel #{i} is out for delivery. Rider 01812{i % 1000000:06d}. Delivery code {1000 + i % 9000}.",
        f"Your order {i} has been delivered. Thank you for shopping.",
        "Flat 40% OFF this weekend! Use code SAVE40. Offer valid till 31 Dec. Shop now shop.example.com",
    ])


def biz(i):
    return random.choice([
        "Dear customer, 5GB for Tk 99, 7 days. Dial *121*3# to activate. Offer valid today only!",
        f"Your electricity bill for Nov-2026 is Tk {900 + i % 3000}. Last date 30-Dec-2026.",
        "Your new balance is Tk 45.20, valid till 14-Jan-2027.",
        "We are updating our app. Visit us at www.example.com for details.",
    ])


addresses = []
for i in range(300):
    addresses.append(("p", f"+88017{10000000 + i * 7919}"))
for i in range(60):
    addresses.append(("p", f"019{20000000 + i * 3571}"))
for n in BANKS:
    addresses.append(("b", n))
for n in SHOPS:
    addresses.append(("s", n))
for i in range(619 - len(addresses)):
    addresses.append(("z", (BIZ[i % len(BIZ)] + (str(i) if i >= len(BIZ) else ""))))

canon = {}
for i, (_, a) in enumerate(addresses, 1):
    db.execute("insert into canonical_addresses(_id, address) values (?,?)", (i, a))
    db.execute("insert into threads(_id, date, message_count, recipient_ids, snippet, snippet_cs, read, type, error, has_attachment) "
               "values (?,?,?,?,?,?,?,?,?,?)", (i, 0, 0, str(i), "", 0, 1, 0, 0, 0))

make = {"p": lambda i: person(), "b": bank, "s": shop, "z": biz}
rows = []
# One person with a long chat, a bank with many receipts, the rest with a long tail.
weights = [1 / (i + 1) ** 0.6 for i in range(len(addresses))]
LONG, BANK = 1, 361
for i in range(10_600):
    t = LONG if i < 2_500 else BANK if i < 3_300 else random.choices(range(1, len(addresses) + 1), weights)[0]
    kind, a = addresses[t - 1]
    out = kind == "p" and random.random() < 0.45
    age = random.random() ** 2.2 * 700 * DAY
    rows.append((t, a, now - int(age) - 60_000, 2 if out else 1, make[kind](i)))
# The long chat's neighbours are recent, so the inbox opens with rows of every kind.
for t in range(1, len(addresses) + 1):
    kind, a = addresses[t - 1]
    rows.append((t, a, now - int((t % 97) * 3.1 * 3_600_000) - 120_000, 1, make[kind](t)))
rows.sort(key=lambda r: r[2])
unread_from = len(rows) - 14
extra = ", sub_id" if "sub_id" in sms_cols else ""
for n, (t, a, d, typ, body) in enumerate(rows):
    read = 0 if typ == 1 and n >= unread_from else 1
    db.execute(
        f"insert into sms(thread_id, address, date, date_sent, read, seen, status, type, body{extra}) values (?,?,?,?,?,?,?,?,?{',?' if extra else ''})",
        (t, a, d, d, read, read, -1, typ, body) + ((1,) if extra else ()))

# ColorOS keeps ordinary texts in the MMS tables: text-only messages of old chats.
mid = 1
for i in range(11_500):
    t = random.randint(1, len(addresses))
    kind, a = addresses[t - 1]
    d = (now - int((300 + random.random() * 900) * DAY)) // 1000
    db.execute("insert into pdu(_id, thread_id, date, msg_box, read, seen, m_type, ct_t, sub_id) values (?,?,?,?,?,?,?,?,?)",
               (mid, t, d, 1, 1, 1, 132, "application/vnd.wap.multipart.related", 1))
    db.execute("insert into part(mid, seq, ct, text, chset) values (?,?,?,?,?)", (mid, 0, "text/plain", make[kind](i), 106))
    mid += 1

# The threads table as the provider's own triggers would leave it.
for t in range(1, len(addresses) + 1):
    d, body, read = db.execute("select date, body, (select min(read) from sms where thread_id=?) from sms where thread_id=? order by date desc limit 1", (t, t)).fetchone()
    c = db.execute("select (select count(*) from sms where thread_id=?) + (select count(*) from pdu where thread_id=?)", (t, t)).fetchone()[0]
    db.execute("update threads set date=?, snippet=?, read=?, message_count=?, error=0 where _id=?", (d, body, read, c, t))
db.commit()
print("sms", db.execute("select count(*) from sms").fetchone(), "mms", db.execute("select count(*) from pdu").fetchone(),
      "threads", db.execute("select count(*) from threads").fetchone(), "unread", db.execute("select count(*) from sms where read=0").fetchone())
print("newest", db.execute("select _id, snippet from threads order by date desc limit 3").fetchall())
db.execute("pragma wal_checkpoint(truncate)")
db.close()
