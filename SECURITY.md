# Security policy

## Report vulnerabilities privately

If **Report a vulnerability** is available on the repository’s GitHub Advisories page, use it to submit a private report. You can also use an established private channel with the maintainer. If you need a private contact, open an issue titled **Request a private security contact** and include only a request for a private channel.

Keep vulnerability details out of public issues, pull requests, and comments. Include the affected commit or version, the potential impact, and steps to reproduce the issue with synthetic data. Redact sensitive values from logs, screenshots, and other attachments.

## Credentials and test data

- Keep passwords, API keys, tokens, and signing keys out of the repository, app binaries, test fixtures, and logs. Revoke or rotate exposed credentials promptly and report the exposure privately.
- Use synthetic data in development, tests, and reports. Real personal or financial data and production accounts are prohibited.
- Simulate financial operations locally or restrict them to the explicitly configured Open Bank Project sandbox. Real-money transactions are prohibited.
