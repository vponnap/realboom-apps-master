-- The per-type answer tables (onboarding_answers_<type>) switch from f_<key> column names to plain ones (full_name), with
-- required fields NOT NULL (see SqlSubmissionAnswerStore / AnswerColumnNames). A table is dropped here ONLY when it holds no
-- rows, so nothing is ever lost; the service recreates every dropped table with the new naming on its next start
-- (AnswerTableSyncRunner syncs each type's published form and copies in completed submissions). A table that is missing is
-- skipped, and one that still has rows is kept as it is: the service keeps writing to it in its old f_<key> naming.
-- Each table is locked first, so a row written by a still-running older instance cannot slip in between check and drop.
DO $$
DECLARE
    answer_table text;
    has_rows     boolean;
BEGIN
    FOREACH answer_table IN ARRAY ARRAY[
        'onboarding_answers_customer',
        'onboarding_answers_driver',
        'onboarding_answers_matrimony_member',
        'onboarding_answers_matrimony_agent_member']
    LOOP
        IF to_regclass(format('%I', answer_table)) IS NULL THEN
            RAISE NOTICE 'Answer table % does not exist; nothing to do', answer_table;
            CONTINUE;
        END IF;
        EXECUTE format('LOCK TABLE %I IN ACCESS EXCLUSIVE MODE', answer_table);
        EXECUTE format('SELECT EXISTS (SELECT 1 FROM %I)', answer_table) INTO has_rows;
        IF has_rows THEN
            RAISE NOTICE 'Answer table % has rows; kept with its existing column names', answer_table;
        ELSE
            EXECUTE format('DROP TABLE %I', answer_table);
            RAISE NOTICE 'Answer table % was empty; dropped, the service recreates it on start', answer_table;
        END IF;
    END LOOP;
END $$;
