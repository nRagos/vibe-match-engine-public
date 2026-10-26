# Main/dev database compatibility

Both branches independently introduced a migration numbered `V11`. The merged history keeps main's existing `V11__create_audience_emotion_profiles.sql` unchanged and places dev's identical canonical cutover SQL at `V14__canonical_eight_emotion_analysis.sql`. V12 and V13 are unchanged and do not depend on V14's added columns.

Fresh databases and databases already migrated from main use the normal startup migration flow. No history repair is needed for them.

For a development database that already applied `V11__canonical_eight_emotion_analysis.sql`:

1. Stop the application and take a database backup.
2. Run [scripts/reconcile-dev-migration-history.sql](scripts/reconcile-dev-migration-history.sql) against that development database. It relabels the already-applied cutover as V14, retaining its checksum. It does not rerun the cutover or delete saved results.
3. Start the merged application once with `--spring.flyway.out-of-order=true`. This allows the previously absent audience V11 to run. V12 and V13 also run if that development database had not applied them yet.
4. Remove that one-off option for subsequent starts.

Do not run Flyway `repair`, change applied migration checksums, or rerun the canonical cutover manually to resolve this numbering collision. Unknown migration histories require inspection; the reconciliation script refuses to guess.

The merge preserves source provenance: Imentiv text uses the transcript when configured, with generated-summary fallback when the transcript service is disabled. Coverage records the actual input kind. Audience reactions remain separate from creator scores. Fallback readings missing an emotion can be displayed and retained, but do not contribute synthetic zeroes to the creator's complete eight-emotion profile.
