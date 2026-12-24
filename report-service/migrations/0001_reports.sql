CREATE TABLE reports (
  id TEXT PRIMARY KEY,
  received_on TEXT NOT NULL,
  kind TEXT NOT NULL,
  reason TEXT NOT NULL,
  note TEXT NOT NULL,
  output TEXT NOT NULL,
  model TEXT NOT NULL,
  app_version TEXT NOT NULL
);

CREATE INDEX reports_received_on ON reports (received_on);
