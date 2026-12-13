-- Device enrollment and parent approval.
CREATE TABLE IF NOT EXISTS managed_devices (
  id UUID PRIMARY KEY,
  child_profile_id UUID NOT NULL REFERENCES child_profiles(id) ON DELETE CASCADE,
  device_name TEXT NOT NULL,
  device_model TEXT NOT NULL,
  app_version TEXT NOT NULL,
  status TEXT NOT NULL CHECK (status IN ('PENDING','APPROVED','REJECTED')),
  registered_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  decided_at TIMESTAMPTZ
);
CREATE INDEX IF NOT EXISTS idx_managed_devices_profile
  ON managed_devices(child_profile_id, registered_at DESC);
