-- Device enrollment, parent approval and authenticated telemetry.
CREATE TABLE IF NOT EXISTS managed_devices (
  id UUID PRIMARY KEY,
  child_profile_id UUID NOT NULL REFERENCES child_profiles(id) ON DELETE CASCADE,
  device_name TEXT NOT NULL,
  device_model TEXT NOT NULL,
  app_version TEXT NOT NULL,
  status TEXT NOT NULL CHECK (status IN ('PENDING','APPROVED','REJECTED')),
  registered_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  decided_at TIMESTAMPTZ,
  last_seen TIMESTAMPTZ,
  device_secret_hash TEXT
);
ALTER TABLE managed_devices ADD COLUMN IF NOT EXISTS last_seen TIMESTAMPTZ;
ALTER TABLE managed_devices ADD COLUMN IF NOT EXISTS device_secret_hash TEXT;
CREATE INDEX IF NOT EXISTS idx_managed_devices_profile
  ON managed_devices(child_profile_id, registered_at DESC);

CREATE TABLE IF NOT EXISTS location_reports (
  id UUID PRIMARY KEY,
  device_id UUID NOT NULL REFERENCES managed_devices(id) ON DELETE CASCADE,
  latitude DOUBLE PRECISION NOT NULL,
  longitude DOUBLE PRECISION NOT NULL,
  accuracy_m DOUBLE PRECISION,
  recorded_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS idx_location_device_time ON location_reports(device_id, recorded_at DESC);

CREATE TABLE IF NOT EXISTS usage_reports (
  id UUID PRIMARY KEY,
  device_id UUID NOT NULL REFERENCES managed_devices(id) ON DELETE CASCADE,
  total_minutes INTEGER NOT NULL,
  app_summary TEXT NOT NULL DEFAULT '',
  recorded_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS idx_usage_device_time ON usage_reports(device_id, recorded_at DESC);

CREATE TABLE IF NOT EXISTS sos_alerts (
  id UUID PRIMARY KEY,
  device_id UUID NOT NULL REFERENCES managed_devices(id) ON DELETE CASCADE,
  message TEXT NOT NULL DEFAULT 'Yardım çağrısı',
  status TEXT NOT NULL DEFAULT 'OPEN',
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  acknowledged_at TIMESTAMPTZ
);
CREATE INDEX IF NOT EXISTS idx_sos_device_time ON sos_alerts(device_id, created_at DESC);

CREATE TABLE IF NOT EXISTS geofences (
  id UUID PRIMARY KEY,
  device_id UUID NOT NULL REFERENCES managed_devices(id) ON DELETE CASCADE,
  name TEXT NOT NULL,
  latitude DOUBLE PRECISION NOT NULL,
  longitude DOUBLE PRECISION NOT NULL,
  radius_m DOUBLE PRECISION NOT NULL CHECK (radius_m BETWEEN 50 AND 5000),
  enabled BOOLEAN NOT NULL DEFAULT TRUE,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  UNIQUE(device_id, name)
);
CREATE TABLE IF NOT EXISTS geofence_state (
  geofence_id UUID NOT NULL REFERENCES geofences(id) ON DELETE CASCADE,
  device_id UUID NOT NULL REFERENCES managed_devices(id) ON DELETE CASCADE,
  inside BOOLEAN NOT NULL,
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  PRIMARY KEY(geofence_id, device_id)
);
CREATE TABLE IF NOT EXISTS geofence_events (
  id UUID PRIMARY KEY,
  geofence_id UUID NOT NULL REFERENCES geofences(id) ON DELETE CASCADE,
  device_id UUID NOT NULL REFERENCES managed_devices(id) ON DELETE CASCADE,
  transition TEXT NOT NULL CHECK (transition IN ('ENTERED','EXITED')),
  created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS idx_geofence_event_device_time ON geofence_events(device_id, created_at DESC);

CREATE TABLE IF NOT EXISTS app_limits (
  id UUID PRIMARY KEY,
  device_id UUID NOT NULL REFERENCES managed_devices(id) ON DELETE CASCADE,
  package_name TEXT NOT NULL,
  daily_limit_minutes INTEGER NOT NULL CHECK (daily_limit_minutes BETWEEN 1 AND 1440),
  enabled BOOLEAN NOT NULL DEFAULT TRUE,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  UNIQUE(device_id, package_name)
);
