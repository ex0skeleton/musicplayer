# Security Policy

## Reporting a Vulnerability

If you discover a security or privacy issue in **MusicWiz**, please open a private security advisory on GitHub rather than disclosing details publicly before a fix is available.

## Security & Privacy Practices

- **No Secrets in Source:** MusicWiz does not require or embed API keys, OAuth client secrets, or signing credentials in this repository.
- **Local-First Storage:** Preferences, playlists, liked songs, and history are stored locally on the user's device.
- **Release Signing:** Contributors building signed releases must keep `.jks` / `.keystore` files and `keystore.properties` outside version control (all ignored via `.gitignore`).
