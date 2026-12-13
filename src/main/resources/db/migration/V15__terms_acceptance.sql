-- When a member agreed to the Terms of Use and Privacy Policy and confirmed they are 18 or older.
-- New accounts must agree before they are created; existing accounts record it at their next sign-in.
ALTER TABLE app_user
    ADD COLUMN terms_accepted_at TIMESTAMP;
