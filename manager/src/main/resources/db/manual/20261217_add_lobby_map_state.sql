ALTER TABLE map_objects
    ADD COLUMN IF NOT EXISTS is_locked BOOLEAN NOT NULL DEFAULT FALSE;

ALTER TABLE live_connections
    ADD COLUMN IF NOT EXISTS selected_map_id BIGINT;

ALTER TABLE live_connections
    ADD COLUMN IF NOT EXISTS map_state TEXT;

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1
        FROM information_schema.table_constraints
        WHERE constraint_name = 'fk_live_connections_selected_map'
          AND table_name = 'live_connections'
    ) THEN
        ALTER TABLE live_connections
            ADD CONSTRAINT fk_live_connections_selected_map
            FOREIGN KEY (selected_map_id) REFERENCES maps(id) ON DELETE SET NULL;
    END IF;
END
$$;
