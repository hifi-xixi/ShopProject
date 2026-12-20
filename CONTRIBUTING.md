# Contributing to E-commerce Platform

Thank you for your interest in improving E-commerce Platform! This is a learning-oriented project, so clear,
focused, and well-explained contributions are especially valuable.

## Reporting issues

- Use the issue templates under `.github/ISSUE_TEMPLATE/`.
- Describe what you expected, what happened, and how to reproduce it.
- Include the affected service/module, environment details (OS, JDK, Node.js), and relevant log
  snippets. **Remove any credentials, tokens, or personal data from logs before posting.**

## Development workflow

1. Fork the repository and create a topic branch from `master` (for example
   `fix/order-status-validation` or `docs/development-guide`).
2. Read [docs/development.md](docs/development.md) for environment setup.
3. Make a focused change. Keep unrelated formatting/refactoring out of the same pull request.
4. Add or update tests when behaviour changes.
5. Run the relevant checks before opening a pull request:

   ```bash
   cd shop-backend && mvn test
   cd ../shop-frontend && npm ci && npm run build
   ```

6. Update the README / `docs/` if you change configuration, APIs, database scripts, or setup steps.
7. Open a pull request using the template and describe what changed and how you verified it.

## Coding conventions

- Java 17, Spring Boot 3.x conventions; keep the existing module and package layout.
- Prefer constructor injection for new classes.
- Never trust client-supplied prices, user ids, or item ownership. Validate against the database and
  the trusted `userId` header injected by the gateway.
- Keep SQL parameterized (MyBatis `#{}` placeholders).
- Configuration values that depend on the environment or contain credentials must go through
  environment variables with an `${ENV_VAR:default}` placeholder and be documented in
  `shop-backend/.env.example` / `shop-frontend/.env.example`.
- Follow the existing response envelope conventions (`R<T>` or `{"message": ...}`) per module.
- Frontend code uses Vue 2 options API and the existing `src/utils/request.js` Axios instances.

## Commit messages

Use Conventional Commits-style messages, for example:

```text
feat: add product management
fix: resolve order status validation
docs: improve project documentation
test: add user service tests
refactor: simplify service implementation
```

Keep each commit focused and explain *why* in the body when the change is not obvious.

## Security

- **Do not commit credentials**, API keys, private keys, tokens, real personal data, or
  environment-specific secrets. Use the `.env.example` files as templates.
- If you discover a security problem, avoid posting working exploit details publicly in an issue;
  contact the repository owner instead.
- Do not re-introduce the old Gitee history without scrubbing the credentials it contains.

## License

By contributing, you agree that your contributions are licensed under the Mulan Permissive Software
License, Version 2 (see [LICENSE](LICENSE)).
