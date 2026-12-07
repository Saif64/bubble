# Sender merge
ADR-008. Merge lives in the data layer (`ConversationRepository.loadConversations` → `mergeSenderSpellings`), so every screen gets merged chats. Thread-id consumers resolve through `threadIds`; navigation maps any thread id to the merged chat's `threadId` (`ConversationRepository.primary`).
