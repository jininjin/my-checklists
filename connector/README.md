# Connector for Claude and ChatGPT

A small Cloudflare Worker that lets Claude and ChatGPT read My checklists, add tasks and steps, and change or tick tasks. It can't delete tasks or lists. It stores nothing; you sign in with your checklist login and your Firebase rules decide what it can reach.

1. Copy `wrangler.example.toml` to `wrangler.toml` and fill in your Firebase project id and web API key.
2. `npx wrangler login`
3. `npx wrangler deploy`
4. Put a long random value in SEAL_KEY: `npx wrangler secret put SEAL_KEY`
5. Add the address it prints, followed by `/mcp`, as a custom connector.

To cut off every connection at once, set a new SEAL_KEY.
