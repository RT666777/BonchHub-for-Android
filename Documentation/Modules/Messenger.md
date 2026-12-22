# Messenger

Chats between students: history in Room, updates over a WebSocket, a Compose timeline.

| Folder | Role |
|---|---|
| `domain/` | Messages, chats, groups, timeline and album layout |
| `data/` | API, repository, photo files |
| `data/local/` | Room tables and the merge rule |
| `data/realtime/` | WebSocket and event order |
| `data/mock/` | Demo server |
| `ui/` | Chat list, chat, groups |

- **One message arrives by three routes**: the HTTP response, a socket event and a history page. `mergeMessage` makes their order irrelevant. It keeps the existing `localId`, the later timestamps and a deletion.
- **`localId` is derived from `clientMessageId`**, so a sent bubble becomes the delivered one instead of appearing twice.
- **Unsent messages live in the outbox table** and survive a restart. The outbox is sent one by one: the first message creates the chat, so the second must wait.
- **A new private chat has a negative id** until the server names the real one. Messages, outbox and the chat move to it in one transaction. Follow the id through `ChatViewModel`; do not store it in a screen.
- **An event is acknowledged only after it is stored.** The server does not repeat acknowledged events.
- **The socket is open only while the app is in the foreground.** The server sends no pushes to a connected user.
- **Renew the token before connecting.** A socket closed with 4401 must not retry with the same token.
- **Tables are scoped by `ownerUserId`**, so two accounts on one phone do not mix.
- **The unread badge is a separate SQL sum**, because it is shown when the chat list is not open.

Letters to teachers are a different feature, `teacherchats`. The university gives only names there, so `TeacherNameKey` matches different spellings of one person.

Preview: `bash Scripts/demo.sh messages/users`. After changing layout, check a long chat, an album, a reply and the keyboard.
