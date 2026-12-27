match /app_config/{docId} {
  allow get: if docId in ['version_control', 'remote_flags', 'in_app_notices', 'support_links', 'domain_presets', 'sync_manifest'] || isAdmin();
  allow list, create, update: if isAdmin();
  allow delete: if false;
}