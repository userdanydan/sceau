-- Published seals, encrypted at rest. Nothing in this table is readable without the server master key AND the
-- seal id (which only holders of the document or its QR know): see vault/SealVault.kt.
create table published_seal (
    -- HMAC-SHA256(lookup key, seal id), hex: finds the row without storing the seal id itself.
    lookup      text        primary key,
    -- AES-256-GCM nonce (12 random bytes) and ciphertext+tag of the PublishedSeal JSON.
    nonce       bytea       not null,
    ciphertext  bytea       not null,
    -- When the server erases the record by itself (retention chosen by the signer, at most 10 years).
    expires_at  timestamptz not null
);

create index published_seal_expires_at on published_seal (expires_at);
