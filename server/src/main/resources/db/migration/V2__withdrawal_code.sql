-- Publication without a shared token (2026-10-11): each seal now carries the HMAC of its own withdrawal code, so
-- only whoever published it (the app that drew the code) can withdraw it. The code itself is never stored.
-- Nullable: rows published before this change have no code and can only be withdrawn by the administrator.
alter table published_seal add column withdrawal_mac bytea;
