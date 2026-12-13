# Bubble v2 · data

No schema or migration change (`bubble.db` stays v5). New reads only: unread SMS and MMS counts per thread from the Android provider, and one `message_meta` lookup per chat to tell whether it is a money sender.
