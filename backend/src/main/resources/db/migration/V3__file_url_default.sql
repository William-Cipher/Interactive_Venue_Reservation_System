-- file_object.url is backfilled with the auto-increment id right after INSERT.
ALTER TABLE file_object MODIFY COLUMN url VARCHAR(255) NOT NULL DEFAULT '';
