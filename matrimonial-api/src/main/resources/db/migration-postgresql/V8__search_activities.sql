-- One row per search a member ran with a premium filter, so a plan's usage can be reported inside the plan's dates - see SearchActivity.
-- No search terms are stored.

CREATE TABLE search_activities (
  id varchar(255) NOT NULL,
  profile_id varchar(255) NOT NULL,
  searched_at timestamptz NOT NULL,
  PRIMARY KEY (id)
);

CREATE INDEX idx_search_activities_profile_searched_at ON search_activities (profile_id, searched_at);
