## Summary
<!-- What changed and why? -->

## Verification
- [ ] `cargo test -p fastdl --lib`
- [ ] `cargo test -p bridge --lib`
- [ ] `./gradlew :shared:testAndroidHostTest :app:testDebugUnitTest -PskipRust --no-daemon`
- [ ] No secrets, personal addon URLs, keystores, or local paths in the diff
