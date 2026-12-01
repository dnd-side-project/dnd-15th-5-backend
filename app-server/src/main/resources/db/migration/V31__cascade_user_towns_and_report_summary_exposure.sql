ALTER TABLE user_towns
    DROP CONSTRAINT user_towns_user_id_fkey,
    ADD CONSTRAINT fk_user_towns_user
        FOREIGN KEY (user_id)
        REFERENCES users (id)
        ON DELETE CASCADE;

ALTER TABLE report_summary_exposure
    DROP CONSTRAINT report_summary_exposure_user_id_fkey,
    ADD CONSTRAINT fk_report_summary_exposure_user
        FOREIGN KEY (user_id)
        REFERENCES users (id)
        ON DELETE CASCADE;
