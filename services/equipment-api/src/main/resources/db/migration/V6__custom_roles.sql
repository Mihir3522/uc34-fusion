-- Custom roles: an administrator can define extra roles that add permissions on top of a user's
-- built-in role. Definitions and assignments live here; identities stay in the identity provider.
CREATE TABLE equipment.custom_role (
    name        VARCHAR(32)  PRIMARY KEY,
    title       VARCHAR(64)  NOT NULL,
    description VARCHAR(255),
    permissions VARCHAR(255) NOT NULL,
    created_by  VARCHAR(64)  NOT NULL,
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT ck_custom_role_name CHECK (name ~ '^[A-Z][A-Z0-9_]{2,31}$'),
    CONSTRAINT ck_custom_role_not_builtin
        CHECK (name NOT IN ('OPERATOR', 'RELIABILITY_ENGINEER', 'PLANT_MANAGER', 'ADMIN')),
    CONSTRAINT ck_custom_role_title CHECK (length(btrim(title)) >= 3),
    CONSTRAINT ck_custom_role_permissions CHECK (permissions ~ '^[A-Z_]+(,[A-Z_]+)*$')
);

CREATE TABLE equipment.user_custom_role (
    username    VARCHAR(64) NOT NULL,
    role_name   VARCHAR(32) NOT NULL REFERENCES equipment.custom_role (name) ON DELETE CASCADE,
    assigned_by VARCHAR(64) NOT NULL,
    assigned_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (username, role_name)
);
CREATE INDEX ix_user_custom_role_role ON equipment.user_custom_role (role_name);

COMMENT ON TABLE equipment.custom_role      IS 'Administrator-defined roles: a named set of extra permissions';
COMMENT ON TABLE equipment.user_custom_role IS 'Which user holds which custom role';
COMMENT ON COLUMN equipment.custom_role.permissions IS 'Comma-separated permission codes from the fixed catalogue';
