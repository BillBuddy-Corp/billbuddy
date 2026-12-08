CREATE TABLE "users" (
  "id" bigserial PRIMARY KEY,
  -- "sub" claim of the Keycloak account; NULL until an older account is linked at first sign-in
  "keycloak_subject" varchar UNIQUE,
  "full_name" varchar NOT NULL,
  "email" varchar UNIQUE NOT NULL,
  "mobile_number" varchar UNIQUE,
  "profile_pic_file_id" bigint,
  "fcm_token" varchar,
  "default_currency" varchar DEFAULT 'INR',
  "email_verified_at" timestamp,
  "mobile_verified_at" timestamp,
  "created_at" timestamp DEFAULT (now()),
  "updated_at" timestamp DEFAULT (now())
);
ALTER TABLE users
ALTER COLUMN created_at DROP DEFAULT,
ALTER COLUMN updated_at DROP DEFAULT;
ALTER TABLE "users" ADD FOREIGN KEY ("profile_pic_file_id") REFERENCES "files" ("id");
