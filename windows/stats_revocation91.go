package main

// Stats sharing is additive per device, but a fresh local opt-in must never
// resurrect a prior grant. Commit even when rows are already cleared in
// memory: a previous failed save may have left stale permissions on disk.
func revokeRegistryStats91(d *devices91) error {
	if d == nil {
		return nil
	}
	n := d.copy91()
	for i := range n.Devices {
		n.Devices[i].Grants.Stats = false
	}
	if err := d.commit91(n); err != nil {
		// Runtime denial survives persistence failure. Force a rewrite before
		// any subsequent enable; never restore permission from this copy.
		d.Registry91 = n
		return err
	}
	return nil
}
