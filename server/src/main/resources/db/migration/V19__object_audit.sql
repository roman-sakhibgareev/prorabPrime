-- No foreign keys: history must survive cascades, account deletion and token rotation.
CREATE TABLE object_audit (
    event_id        BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    occurred_at     TIMESTAMPTZ NOT NULL DEFAULT clock_timestamp(),
    action          TEXT NOT NULL,
    object_id       UUID NOT NULL,
    photo_id        UUID,
    owner_id        UUID NOT NULL,
    old_title       TEXT,
    old_address     TEXT,
    new_title       TEXT,
    new_address     TEXT,
    actor_id        UUID DEFAULT nullif(current_setting('prorab.actor', true), '')::uuid,
    token_id        UUID DEFAULT nullif(current_setting('prorab.token_id', true), '')::uuid,
    token_source    TEXT DEFAULT nullif(current_setting('prorab.source', true), ''),
    request_id      UUID DEFAULT nullif(current_setting('prorab.request_id', true), '')::uuid,
    client_platform TEXT DEFAULT nullif(current_setting('prorab.platform', true), ''),
    client_instance UUID DEFAULT nullif(current_setting('prorab.instance', true), '')::uuid
);

CREATE INDEX object_audit_object_idx ON object_audit (object_id, event_id);
CREATE INDEX object_audit_owner_idx ON object_audit (owner_id, occurred_at);
CREATE INDEX object_audit_request_idx ON object_audit (request_id) WHERE request_id IS NOT NULL;

CREATE FUNCTION audit_object_change() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE
    operation TEXT;
BEGIN
    operation := CASE
        WHEN TG_OP = 'INSERT' THEN 'CREATE'
        WHEN TG_OP = 'DELETE' THEN 'PERMANENT_DELETE'
        WHEN OLD.deleted_at IS NULL AND NEW.deleted_at IS NOT NULL THEN 'DELETE'
        WHEN OLD.deleted_at IS NOT NULL AND NEW.deleted_at IS NULL THEN 'RESTORE'
        ELSE 'EDIT'
    END;
    INSERT INTO object_audit (action, object_id, owner_id, old_title, old_address, new_title, new_address)
    VALUES (operation, coalesce(NEW.id, OLD.id), coalesce(NEW.owner_id, OLD.owner_id),
            OLD.title, OLD.address, NEW.title, NEW.address);

    -- Capture the children before the FK cascade removes their parent context.
    IF TG_OP = 'DELETE' THEN
        INSERT INTO object_audit (action, object_id, photo_id, owner_id, old_title, old_address)
        SELECT 'PHOTO_PERMANENT_DELETE', OLD.id, id, OLD.owner_id, OLD.title, OLD.address
        FROM photos WHERE object_id = OLD.id;
        RETURN OLD;
    END IF;
    RETURN NEW;
END;
$$;

-- Exclude automatic touches, geocoding and cover maintenance.
CREATE TRIGGER audit_object_write AFTER INSERT OR UPDATE OF title, address, status, client_name,
    client_phone, notes, chat_link, custom_fields, deleted_at ON objects
    FOR EACH ROW EXECUTE FUNCTION audit_object_change();
CREATE TRIGGER audit_object_delete BEFORE DELETE ON objects
    FOR EACH ROW EXECUTE FUNCTION audit_object_change();

CREATE FUNCTION audit_photo_change() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    -- On cascade the parent is already gone and the object trigger recorded the deletion.
    INSERT INTO object_audit (action, object_id, photo_id, owner_id, old_title, old_address, new_title, new_address)
    SELECT CASE WHEN TG_OP = 'DELETE' THEN 'PHOTO_PERMANENT_DELETE'
                WHEN NEW.deleted_at IS NULL THEN 'PHOTO_RESTORE' ELSE 'PHOTO_DELETE' END,
           id, OLD.id, owner_id, title, address, title, address
    FROM objects WHERE id = OLD.object_id;
    RETURN NULL;
END;
$$;

CREATE TRIGGER audit_photo_write AFTER DELETE OR UPDATE OF deleted_at ON photos
    FOR EACH ROW EXECUTE FUNCTION audit_photo_change();
