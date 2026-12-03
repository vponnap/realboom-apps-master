-- Account avatar: a picture of the account holder themselves, stored as a
-- FileStorageService ref (see User.avatarFileId). Distinct from profile photos,
-- which hang off the profiles table - ops accounts have no profile row at all.
ALTER TABLE users ADD COLUMN avatar_file_id VARCHAR(255) NULL;
