CREATE TABLE messages (
    id              UUID          PRIMARY KEY,
    conversation_id VARCHAR(255)  NOT NULL,
    sender          VARCHAR(50)   NOT NULL,
    recipient       VARCHAR(50)   NOT NULL,
    text            VARCHAR(2000) NOT NULL,
    sent_at         TIMESTAMPTZ   NOT NULL
);

CREATE INDEX idx_messages_conversation_id_id ON messages (conversation_id, id);