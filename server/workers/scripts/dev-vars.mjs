// `npm run dev`: a random ADMIN_TOKEN for the local Worker, in `.dev.vars` (git-ignored), so no admin token ever
// sits in the public repo. Prints it for `scripts/worker-admin.sh` and `:server:contractTest`.
import { randomBytes } from "node:crypto";
import { existsSync, readFileSync, writeFileSync } from "node:fs";

const file = new URL("../.dev.vars", import.meta.url);
if (!existsSync(file) || !/^ADMIN_TOKEN=/m.test(readFileSync(file, "utf8"))) {
  writeFileSync(file, `ADMIN_TOKEN=${randomBytes(32).toString("base64url")}\n`, { mode: 0o600 });
}
const token = readFileSync(file, "utf8").match(/^ADMIN_TOKEN=(.*)$/m)[1];
console.log(`Local ADMIN_TOKEN (in server/workers/.dev.vars): export AJEDREZ_ADMIN_TOKEN=${token}`);
