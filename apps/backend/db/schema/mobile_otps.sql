-- 6-digit SMS codes, with an attempt counter because a short code can be guessed.
CREATE TABLE "mobile_otps" (
  "id" bigserial PRIMARY KEY,
  "user_id" bigint NOT NULL,
  "code_hash" varchar NOT NULL,
  "revoked" boolean NOT NULL DEFAULT false,
  "attempts_remaining" integer NOT NULL,
  "expires_at" timestamp NOT NULL,
  "used_at" timestamp,
  "created_at" timestamp DEFAULT (now())
);
ALTER TABLE "mobile_otps" ADD FOREIGN KEY ("user_id") REFERENCES "users" ("id");
