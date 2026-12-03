(() => {
  const iconPaths = {
    menu: '<path d="M4 6h16M4 12h16M4 18h16"/>',
    close: '<path d="m6 6 12 12M18 6 6 18"/>',
    sun: '<circle cx="12" cy="12" r="4"/><path d="M12 2v2m0 16v2M4.93 4.93l1.42 1.42m11.3 11.3 1.42 1.42M2 12h2m16 0h2M4.93 19.07l1.42-1.42m11.3-11.3 1.42-1.42"/>',
    moon: '<path d="M20.9 13A9 9 0 0 1 11 3.1 9 9 0 1 0 20.9 13Z"/>',
    home: '<path d="m3 10 9-7 9 7v10a1 1 0 0 1-1 1h-5v-7H9v7H4a1 1 0 0 1-1-1Z"/>',
    chat: '<path d="M21 11.5a8.4 8.4 0 0 1-.9 3.8 8.5 8.5 0 0 1-7.6 4.7 8.4 8.4 0 0 1-3.8-.9L3 21l1.9-5.7a8.4 8.4 0 0 1-.9-3.8 8.5 8.5 0 0 1 4.7-7.6 8.4 8.4 0 0 1 3.8-.9h.5a8.5 8.5 0 0 1 8 8Z"/>',
    folder: '<path d="M3 7a2 2 0 0 1 2-2h5l2 2h7a2 2 0 0 1 2 2v9a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2Z"/>',
    settings: '<path d="M12 8.5a3.5 3.5 0 1 0 0 7 3.5 3.5 0 0 0 0-7Z"/><path d="m19.4 15 .1.1a1.8 1.8 0 1 1-2.6 2.6l-.1-.1a1.8 1.8 0 0 0-3 .9v.2a1.8 1.8 0 1 1-3.6 0v-.2a1.8 1.8 0 0 0-3-.9l-.1.1a1.8 1.8 0 1 1-2.6-2.6l.1-.1a1.8 1.8 0 0 0-.9-3h-.2a1.8 1.8 0 1 1 0-3.6h.2a1.8 1.8 0 0 0 .9-3l-.1-.1a1.8 1.8 0 1 1 2.6-2.6l.1.1a1.8 1.8 0 0 0 3-.9v-.2a1.8 1.8 0 1 1 3.6 0v.2a1.8 1.8 0 0 0 3 .9l.1-.1a1.8 1.8 0 1 1 2.6 2.6l-.1.1a1.8 1.8 0 0 0 .9 3h.2a1.8 1.8 0 1 1 0 3.6h-.2a1.8 1.8 0 0 0-.9 3Z"/>',
    sliders: '<path d="M4 21v-7m0-4V3m8 18v-9m0-4V3m8 18v-5m0-4V3M2 14h4m4-6h4m4 8h4"/>',
    palette: '<path d="M12 3a9 9 0 1 0 0 18h1.2a1.8 1.8 0 0 0 1.3-3.1 1.8 1.8 0 0 1 1.3-3.1h1.7A3.5 3.5 0 0 0 21 11.3C21 6.7 16.9 3 12 3Z"/><path d="M7.5 11h.01M10 7.5h.01M14 7.5h.01M16.5 11h.01"/>',
    bot: '<rect x="4" y="7" width="16" height="13" rx="3"/><path d="M12 3v4m-4 5h.01M16 12h.01M8 16h8M2 11v5m20-5v5"/>',
    key: '<circle cx="8" cy="15" r="4"/><path d="m10.8 12.2 8.7-8.7 2 2-2 2 1.5 1.5-2 2-1.5-1.5-4.7 4.7"/>',
    wrench: '<path d="M14.7 6.3a5 5 0 0 0-6.6 6.6L3 18l3 3 5.1-5.1a5 5 0 0 0 6.6-6.6L14 13l-3-3Z"/>',
    puzzle: '<path d="M19 13h-2a2 2 0 1 0-4 0v2h-3v-2a2 2 0 1 0-4 0v2H4v-4h2a2 2 0 1 0 0-4H4V4h5v2a2 2 0 1 0 4 0V4h4v2a2 2 0 1 0 4 0V4h1v9Z"/>',
    user: '<circle cx="12" cy="8" r="4"/><path d="M4 21a8 8 0 0 1 16 0"/>',
    shield: '<path d="M12 22s8-4 8-11V5l-8-3-8 3v6c0 7 8 11 8 11Z"/><path d="m9 12 2 2 4-4"/>',
    check: '<path d="m5 12 4 4L19 6"/>',
    chevron: '<path d="m9 18 6-6-6-6"/>',
    plus: '<path d="M12 5v14M5 12h14"/>',
    search: '<circle cx="11" cy="11" r="7"/><path d="m20 20-4-4"/>',
    info: '<circle cx="12" cy="12" r="10"/><path d="M12 16v-4m0-4h.01"/>',
    alert: '<path d="m10.3 3.9-8 14A2 2 0 0 0 4 21h16a2 2 0 0 0 1.7-3.1l-8-14a2 2 0 0 0-3.4 0Z"/><path d="M12 9v4m0 4h.01"/>',
    refresh: '<path d="M20 7v5h-5M4 17v-5h5"/><path d="M5.6 9A7 7 0 0 1 17.5 6.5L20 12M4 12l2.5 5.5A7 7 0 0 0 18.4 15"/>',
    download: '<path d="M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4m4-5 5 5 5-5m-5 5V3"/>',
    upload: '<path d="M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4m12-7-5-5-5 5m5-5v12"/>',
    trash: '<path d="M3 6h18m-2 0-.9 14H5.9L5 6m3 0V4h8v2m-7 4v6m4-6v6"/>',
    spark: '<path d="m12 3 1.9 5.8L20 11l-6.1 2.2L12 19l-2-5.8L4 11l6-2.2L12 3Zm7 12 .8 2.2L22 18l-2.2.8L19 21l-.8-2.2L16 18l2.2-.8L19 15Z"/>',
    globe: '<circle cx="12" cy="12" r="10"/><path d="M2 12h20M12 2a15.3 15.3 0 0 1 4 10 15.3 15.3 0 0 1-4 10 15.3 15.3 0 0 1-4-10 15.3 15.3 0 0 1 4-10Z"/>',
    clock: '<circle cx="12" cy="12" r="10"/><path d="M12 6v6l4 2"/>',
    database: '<ellipse cx="12" cy="5" rx="9" ry="3"/><path d="M3 5v14c0 1.7 4 3 9 3s9-1.3 9-3V5M3 12c0 1.7 4 3 9 3s9-1.3 9-3"/>',
    git: '<circle cx="6" cy="3" r="2"/><circle cx="18" cy="6" r="2"/><circle cx="6" cy="21" r="2"/><path d="M6 5v14m12-11a6 6 0 0 1-6 6H6"/>',
    terminal: '<path d="m4 17 6-6-6-6m8 14h8"/>',
    eye: '<path d="M2 12s3.6-7 10-7 10 7 10 7-3.6 7-10 7-10-7-10-7Z"/><circle cx="12" cy="12" r="3"/>',
  };

  const icon = (name) => `<span class="icon" aria-hidden="true"><svg viewBox="0 0 24 24">${iconPaths[name] || iconPaths.spark}</svg></span>`;
  const categories = [
    { id: 'general', title: 'General', description: 'Tune language, voice, and how DORAI AI behaves.', icon: 'sliders' },
    { id: 'appearance', title: 'Appearance', description: 'Shape the visual experience, theme, and accessibility.', icon: 'palette' },
    { id: 'agent', title: 'Agent', description: 'Configure agent behavior, memory, and notifications.', icon: 'bot' },
    { id: 'providers', title: 'AI Providers', description: 'Connect providers and manage the models available to DORAI AI.', icon: 'key' },
    { id: 'tools', title: 'Tools / Skills', description: 'Connect your agent to the tools, services, and skills you trust.', icon: 'wrench' },
    { id: 'mcp', title: 'Integrations / MCP', description: 'Manage Model Context Protocol servers and developer integrations.', icon: 'puzzle' },
    { id: 'workspace', title: 'Workspace', description: 'Connect GitHub and choose projects for your local workspace.', icon: 'git' },
    { id: 'account', title: 'Account & Data', description: 'Review your account, privacy, and data controls.', icon: 'user' },
  ];

  const themes = [
    ['OG Shine', '#160b2b', '#261445', '#ed176a'], ['Dark', '#080e1b', '#17243a', '#28c9e0'],
    ['Midnight', '#08152c', '#102a4c', '#14c9d8'], ['Lilac', '#f5f0ff', '#e6d9ff', '#8051e8'],
    ['Peach', '#fff5ee', '#ffe0d1', '#ef713c'], ['Dusk', '#211428', '#352044', '#f5a20b'],
    ['Seafoam', '#ecfff8', '#c7f4e5', '#08a47a'], ['Graphite', '#191b21', '#2c3039', '#a9b3c1'],
    ['Daybreak', '#f5f8ff', '#dce7ff', '#3578f6'], ['Sherbet', '#fff3f8', '#ffe0ee', '#e91e70'],
    ['Paper', '#fbf8f2', '#eee8db', '#a85722'], ['Carbon', '#0d1115', '#1d252d', '#50a2ff'],
    ['Ocean', '#071b30', '#123755', '#1cadd0'],
  ];

  const section = (title, body, subtitle = '', meta = '') => `
    <section class="section">
      <div class="section-heading"><div><h2>${title}</h2>${subtitle ? `<p>${subtitle}</p>` : ''}</div>${meta ? `<span class="section-meta">${meta}</span>` : ''}</div>
      ${body}
    </section>`;
  const card = (body, extra = '') => `<div class="card ${extra}">${body}</div>`;
  const row = (title, description, checked = true, extra = '') => `
    <div class="setting-row"><div class="setting-copy"><strong>${title}</strong><span>${description}</span></div>${extra}<button class="switch" type="button" role="switch" aria-checked="${checked}" aria-label="${title}"></button></div>`;
  const badge = (text, kind = 'neutral') => `<span class="badge ${kind}">${text}</span>`;
  const button = (text, kind = '', action = '', symbol = '') => `<button class="button ${kind}" type="button" ${action ? `data-action="${action}"` : ''}>${symbol ? icon(symbol) : ''}${text}</button>`;
  const segmented = (items, selected, group) => `<div class="segmented" role="group" aria-label="${group}">${items.map((item) => `<button type="button" class="segment ${item === selected ? 'active' : ''}" data-segment="${group}" aria-pressed="${item === selected}">${item}</button>`).join('')}</div>`;
  const range = (label, value, min, max, unit = '%') => `
    <div class="range-row"><span class="range-label">${label}</span><output class="range-value">${value}${unit}</output><input class="range-track" type="range" min="${min}" max="${max}" value="${value}" aria-label="${label}"/><div class="range-labels"><span>${min}${unit}</span><span>${max}${unit}</span></div></div>`;

  const renderers = {
    general: () => `
      <div class="content-grid">
        <div class="column-stack">
          ${section('Language & Region', card(`
            <div class="card-title-row"><div><h3 class="card-title">App language</h3><p class="card-description">Choose the language used across DORAI AI.</p></div>${badge('Default · Bengali', 'accent')}</div>
            <div class="choice-row" style="margin-top:14px"><button class="choice active" data-choice="language">বাংলা</button><button class="choice" data-choice="language">English</button></div>
            <div class="divider"></div>${row('Follow device locale', 'Use the operating system language when available.', false)}`))}
          ${section('Voice & Text-to-Speech', card(`
            <div class="card-title-row"><div><h3 class="card-title">Text-to-Speech</h3><p class="card-description">Fine-tune the pacing and tone of spoken responses.</p></div>${badge('Ready', 'success')}</div>
            ${range('Speech speed', 100, 70, 130)}${range('Voice pitch', 100, 80, 120)}${range('Volume', 80, 0, 100)}`))}
        </div>
        <div class="column-stack">
          ${section('Agent behavior', card(`${row('Show activity timeline', 'Show each step in the Agent activity view.', true)}${row('Auto-run read-only tools', 'Allow read_file and search without asking first.', true)}${row('Keep conversations on this device', 'Use local storage for chats and settings.', true)}`))}
          ${section('Runtime', card(`
            <div class="card-title-row"><div><h3 class="card-title">Application updates</h3><p class="card-description">You are running the latest stable build.</p></div>${badge('v1.8.4 · Current', 'success')}</div>
            <div class="divider"></div><div class="card-title-row"><span class="card-description">Last checked today at 9:42 AM</span>${button('Check again', 'small', 'toast-check', 'refresh')}</div>`))}
          ${section('Privacy', `<div class="notice">${icon('shield')}<span>Provider keys, conversations, and local model files are stored on this device. You control what gets synced.</span></div>`)}
        </div>
      </div>`,

    appearance: () => {
      const tileMarkup = themes.map(([name, bg, surface, accent]) => `
        <button class="theme-tile ${name === 'OG Shine' ? 'selected' : ''}" type="button" data-theme-choice="${name}" aria-pressed="${name === 'OG Shine'}">
          <span class="theme-swatch" style="--swatch-bg:${bg};--swatch-surface:${surface};--swatch-accent:${accent}"><i class="swatch-dot"></i><i class="swatch-panel"></i></span>
          <span class="theme-name">${name}</span>${name === 'OG Shine' ? `<span class="selected-check">${icon('check')}</span>` : ''}
        </button>`).join('');
      return `<div class="content-grid">
        <div class="column-stack">
          ${section('Theme presets', card(`<div class="card-title-row"><div><h3 class="card-title">Choose your workspace look</h3><p class="card-description">A theme changes the app surfaces, accents, and status colors together.</p></div>${badge('13 themes', 'neutral')}</div><div class="divider"></div><div class="theme-grid">${tileMarkup}</div>`))}
        </div>
        <div class="column-stack">
          ${section('Display preferences', card(`${row('Match device appearance', 'Automatically switch between light and dark.', true)}${row('Reduce motion', 'Use calmer transitions across the app.', false)}${row('High contrast controls', 'Emphasize focus and selected states.', false)}`))}
          ${section('Preview', card(`<div class="card-title-row"><div><h3 class="card-title">Your current theme</h3><p class="card-description">OG Shine · Deep violet surfaces with a bright magenta accent.</p></div>${badge('Selected', 'accent')}</div><div class="divider"></div><div class="choice-row"><button class="choice active" data-choice="surface">Raised surfaces</button><button class="choice" data-choice="surface">Flat surfaces</button></div>`))}
          ${section('Accessibility', `<div class="notice">${icon('info')}<span>Theme choices preserve readable text contrast and clear status colors in every mode.</span></div>`)}
        </div>
      </div>`;
    },

    agent: () => `
      <div class="content-grid">
        <div class="column-stack">
          ${section('Agent behavior', card(`<div class="card-title-row"><div><h3 class="card-title">Default mode</h3><p class="card-description">Choose how the agent approaches a new task.</p></div>${badge('Build', 'accent')}</div><div style="margin-top:13px">${segmented(['Ask', 'Plan', 'Build', 'Review'], 'Build', 'Default mode')}</div><div class="mode-summary" style="margin-top:10px">Edits files and runs commands, asking before risky steps.</div>`))}
          ${section('Approval policy', card(`<div class="card-title-row"><div><h3 class="card-title">When should the agent pause?</h3><p class="card-description">The policy applies to shell commands and file changes.</p></div></div><div style="margin-top:13px">${segmented(['Ask for everything', 'Ask for edits & shell'], 'Ask for edits & shell', 'Approval policy')}</div>`))}
          ${section('Memory', card(`<div class="card-title-row"><div><h3 class="card-title">Soul instructions</h3><p class="card-description">A durable description of how your assistant should work with you.</p></div>${badge('Saved', 'success')}</div><textarea class="field" rows="4" style="height:auto;padding:11px;margin-top:12px;resize:vertical">You are a personal assistant who grows with your user. Be concise, thoughtful, and careful with local files.</textarea><div class="card-title-row" style="margin-top:10px"><span class="section-meta">102 / 4,000 characters</span>${button('Save changes', 'small primary', 'toast-save')}</div>`))}
        </div>
        <div class="column-stack">
          ${section('Runtime controls', card(`${row('Activity timeline', 'Show steps as a rail in the Agent activity view.', true)}${row('Auto-run read-only tools', 'Run file reads and search without approval.', true)}${row('Enable agent memory', 'Let the agent recall saved facts between chats.', true)}`))}
          ${section('Scheduled tasks', card(`<div class="card-title-row"><div><h3 class="card-title">Daily project digest</h3><p class="card-description">Summarize project activity every weekday morning.</p></div>${badge('Next · 9:00 AM', 'neutral')}</div><div class="divider"></div><div class="card-title-row"><span class="card-description">Last run completed successfully.</span>${button('Manage tasks', 'small outline-accent', 'toast-tasks')}</div>`))}
          ${section('Notifications', card(`${row('Heartbeat checks', 'Let the agent check for work on a schedule.', false)}${row('Firebase alerts', 'Send important runtime alerts to this device.', true)}${row('Email sync', 'Read new mail when an account is connected.', false)}`))}
        </div>
      </div>`,

    providers: () => `
      <div class="content-stack">
        <section class="section"><div class="metric-grid">
          <div class="metric"><div class="metric-label">CONFIGURED</div><div class="metric-value">2</div><div class="metric-note">providers ready</div></div>
          <div class="metric"><div class="metric-label">ACTIVE MODEL</div><div class="metric-value" style="font-size:14px">Gemini 2.5</div><div class="metric-note">Google AI Studio</div></div>
          <div class="metric"><div class="metric-label">LOCAL MODELS</div><div class="metric-value">1</div><div class="metric-note">available offline</div></div>
        </div></section>
        <div class="content-grid">
          <div class="column-stack">
            ${section('Connected providers', card(`<div class="service-list">
              <article class="service-card"><div class="service-top"><div class="service-logo">G</div><div class="service-info"><strong>Google AI Studio</strong><span>••••••••••••K8pQ · Gemini 2.5 Flash</span></div>${badge('Connected', 'success')}</div><div class="service-detail"><label>Default model<select><option>Gemini 2.5 Flash</option><option>Gemini 2.5 Pro</option></select></label>${button('Edit', 'small', 'toast-edit')}</div></article>
              <article class="service-card"><div class="service-top"><div class="service-logo">O</div><div class="service-info"><strong>OpenRouter</strong><span>••••••••••••x19B · 4 models enabled</span></div>${badge('Connected', 'success')}</div><div class="service-detail"><label>Default model<select><option>Auto (try all)</option><option>Claude Sonnet</option></select></label>${button('Edit', 'small', 'toast-edit')}</div></article>
              <article class="service-card"><div class="service-top"><div class="service-logo">L</div><div class="service-info"><strong>Gemma Local</strong><span>On-device · 5.4 GB model storage</span></div>${badge('Offline ready', 'neutral')}</div><div class="service-detail"><label>Downloaded model<select><option>Gemma 3 1B · Q4</option><option>Download another…</option></select></label>${button('Manage', 'small', 'toast-local')}</div></article>
            </div>`))}
          </div>
          <div class="column-stack">
            ${section('Fallback & privacy', card(`${row('Use as fallback', 'Try the built-in free service if a provider fails.', true)}<div class="notice warning" style="margin-top:10px">${icon('alert')}<span>Failed chats may be routed to the built-in free service and will leave this device.</span></div>`))}
            ${section('Add a provider', card(`<div class="provider-tiles">
              <button class="provider-tile" data-action="toast-provider"><span class="service-logo">G</span><span>Google AI Studio</span></button>
              <button class="provider-tile" data-action="toast-provider"><span class="service-logo">O</span><span>OpenRouter</span></button>
              <button class="provider-tile" data-action="toast-provider"><span class="service-logo">+</span><span>Custom endpoint</span></button>
            </div><button class="text-button" data-action="toast-provider" style="margin-top:12px">Browse all providers ${icon('chevron')}</button>`))}
            ${section('Free tier', card(`<div class="card-title-row"><div><h3 class="card-title">Community supported</h3><p class="card-description">Sponsorship helps keep free access available to everyone.</p></div>${badge('Local first', 'accent')}</div><div class="divider"></div>${button('Become a GitHub sponsor', 'small outline-accent', 'toast-sponsor')}`))}
          </div>
        </div>
      </div>`,

    tools: () => `
      <div class="content-stack">
        ${section('Plugins', `<p class="card-description">Enable or disable the tools your agent can run. Risky actions pause for approval.</p>`, '', '5 available · 2 run automatically')}
        <div class="content-grid">
          <div class="column-stack">
            ${section('Built-in tools', `<div class="tool-grid">
              ${[['read_file', 'Read files', 'Read project files and previews.', 'Auto', 'success'], ['search', 'Search code', 'Find symbols and text in a project.', 'Auto', 'success'], ['edit_file', 'Edit files', 'Create and update files with review.', 'Asks first', 'warning'], ['shell', 'Run commands', 'Use the sandbox terminal for commands.', 'Asks first', 'warning'], ['web_search', 'Search the web', 'Find current information online.', 'Asks first', 'warning']].map(([id, title, desc, policy, color]) => `<article class="tool-card"><div class="tool-card-top"><div class="setting-copy"><code>${id}</code><span>${desc}</span></div><button class="switch" role="switch" aria-checked="true" aria-label="Enable ${title}"></button></div><div class="tool-risk">${badge(policy, color)}</div></article>`).join('')}
            </div>`)}
          </div>
          <div class="column-stack">
            ${section('Skills', `<p class="card-description">Reusable workflows that the agent can call from chat.</p>`, '', '3 installed')}
            <div class="skill-grid">
              ${[['Code review', 'Review changes for correctness and regressions.', 'shield'], ['Git commit messages', 'Write clear conventional commit messages.', 'git'], ['Compose UI tips', 'Audit state, semantics, and recomposition.', 'spark']].map(([title, desc, symbol]) => `<article class="skill-card"><div class="skill-card-top"><span class="skill-mark">${icon(symbol)}</span><div class="setting-copy"><strong>${title}</strong><span>${desc}</span></div><button class="switch" role="switch" aria-checked="true" aria-label="Enable ${title}"></button></div></article>`).join('')}
            </div>
            ${section('Safety', `<div class="notice">${icon('shield')}<span>High-risk actions ask for confirmation before they run. You can change the policy for each tool above.</span></div>`)}
            ${section('Integration requests', card(`<div class="card-title-row"><div><h3 class="card-title">Missing a tool?</h3><p class="card-description">Suggest an automation or integration for a future release.</p></div>${button('Request integration', 'small outline-accent', 'toast-request')}</div>`))}
          </div>
        </div>
      </div>`,

    mcp: () => `
      <div class="content-stack">
        <div class="metric-grid">
          <div class="metric"><div class="metric-label">CONNECTED</div><div class="metric-value">1</div><div class="metric-note">local connector</div></div>
          <div class="metric"><div class="metric-label">AVAILABLE</div><div class="metric-value">21</div><div class="metric-note">curated connectors</div></div>
          <div class="metric"><div class="metric-label">SECURITY</div><div class="metric-value" style="font-size:14px">Protected</div><div class="metric-note">private hosts blocked</div></div>
        </div>
        <div class="search-toolbar"><label class="search-wrap">${icon('search')}<input class="field" id="connectorSearch" placeholder="Search connectors" aria-label="Search connectors" /></label>${button('Filter', 'small', 'toast-filter', 'sliders')}${button('Add server', 'small primary', 'modal-add-mcp', 'plus')}</div>
        <div class="content-grid">
          <div class="column-stack">
            ${section('Your connectors', card(`<div class="service-list">
              <article class="service-card"><div class="service-top"><div class="service-logo">D</div><div class="service-info"><strong>Local SQLite Bridge</strong><span>localhost:8080/mcp · 7 tools</span></div>${badge('Connected', 'success')}</div><div class="service-detail"><label>Available tools<select><option>7 enabled</option><option>Configure tools</option></select></label>${button('Test', 'small outline-accent', 'toast-test')}</div></article>
            </div>`))}
          </div>
          <div class="column-stack">
            ${section('Discover connectors', `<div class="connector-table" id="connectorResults">
              ${[['Context7', 'Up-to-date library and framework docs', 'T'], ['MDN', 'Web docs, search, and browser compatibility', 'M'], ['DeepWiki', 'AI-powered docs for any GitHub repo', 'D'], ['Tavily', 'Search the web with citations', 'T'], ['Notion', 'Find and read team knowledge', 'N']].map(([name, desc, mark]) => `<article class="connector-row" data-search="${name.toLowerCase()} ${desc.toLowerCase()}"><div class="connector-heading"><span class="service-logo">${mark}</span><div class="setting-copy"><strong>${name}</strong><p>${desc}</p></div></div>${button('Add', 'small outline-accent', 'toast-connector')}</article>`).join('')}
            </div>`)}
            ${section('Connection safety', `<div class="notice">${icon('shield')}<span>Private network addresses are blocked and every redirect is checked again before connection.</span></div>`)}
          </div>
        </div>
      </div>`,

    workspace: () => `
      <div class="content-grid">
        <div class="column-stack">
          ${section('GitHub connection', card(`<div class="account-hero"><span class="service-logo" style="width:44px;height:44px;border-radius:14px;color:var(--text)">${icon('git')}</span><div class="setting-copy"><strong>Connect a GitHub account</strong><span>Browse repositories and clone projects into your local workspace.</span></div></div><div class="divider"></div><div class="card-title-row"><span class="card-description">Read-only access to repositories you choose.</span>${button('Connect GitHub', 'primary', 'toast-github')}</div>`))}
          ${section('Workspace defaults', card(`${row('Open projects in this workspace', 'Use your selected local project in new chats.', true)}${row('Remember the last active project', 'Return to the project you used most recently.', true)}${row('Sync status on open', 'Check for fast-forward updates when a project opens.', false)}`))}
          ${section('Local environment', card(`<div class="card-title-row"><div><h3 class="card-title">Sandbox status</h3><p class="card-description">Linux environment ready for tools and project work.</p></div>${badge('Running', 'success')}</div><div class="divider"></div><div class="metric-grid"><div class="metric"><div class="metric-label">PROJECTS</div><div class="metric-value">3</div></div><div class="metric"><div class="metric-label">DISK FREE</div><div class="metric-value" style="font-size:16px">18.2 GB</div></div><div class="metric"><div class="metric-label">BRANCH</div><div class="metric-value" style="font-size:14px">main</div></div></div>`))}
        </div>
        <div class="column-stack">
          ${section('Repositories', card(`<div class="card-title-row"><div><h3 class="card-title">Choose a project</h3><p class="card-description">Repositories are cloned to local storage.</p></div>${button('Refresh', 'small', 'toast-repos', 'refresh')}</div><div class="divider"></div>
            ${[['habibbrox2/dorai-notes', 'Private · Updated 2 hours ago'], ['habibbrox2/dorai-app', 'Private · Updated yesterday'], ['habibbrox2/ui-kit', 'Public · Updated 4 days ago']].map(([name, meta]) => `<div class="repo-card"><span class="repo-avatar">${icon('git')}</span><div class="repo-info"><strong>${name}</strong><span>${meta}</span></div><button class="button small" data-action="select-repo" data-repo="${name}">Select</button></div>`).join('')}`))}
          ${section('Clone project', card(`<label class="field-label">Project folder<input class="field" value="dorai-notes" /></label><label class="field-label" style="margin-top:10px">Local path<input class="field" value="projects/dorai-notes" readonly /></label><div class="card-title-row" style="margin-top:12px"><span class="section-meta">Clones use a shallow checkout.</span>${button('Clone project', 'primary', 'toast-clone')}</div>`))}
        </div>
      </div>`,

    account: () => `
      <div class="content-grid">
        <div class="column-stack">
          ${section('Local account', card(`<div class="account-hero"><div class="account-avatar">H</div><div class="setting-copy"><strong>Local Device Account</strong><span>Offline-first · No remote tracking</span></div>${badge('On device', 'accent')}</div>`))}
          ${section('Privacy & security', card(`${row('Local-only storage', 'Keep chats, provider keys, and app data on this device.', true)}<div class="notice" style="margin-top:11px">${icon('info')}<span>Cloud sync is off while local-only storage is enabled.</span></div><div class="divider"></div><div class="card-title-row"><div><h3 class="card-title">DORAI Cloud</h3><p class="card-description">Sign in to sync encrypted settings and memories across devices.</p></div>${badge('Not set up', 'neutral')}</div><div style="margin-top:12px"><button class="social-button" data-action="toast-sign-in"><span class="social-dot">G</span>Continue with Google</button><button class="social-button" data-action="toast-sign-in"><span class="social-dot">f</span>Continue with Facebook</button><button class="social-button" data-action="toast-sign-in"><span class="social-dot">⌘</span>Continue with GitHub</button><button class="button" data-action="toast-sign-in" style="width:100%;margin-top:7px">Sign in with email</button></div>`))}
        </div>
        <div class="column-stack">
          ${section('Data controls', card(`<div class="action-list">
            <div class="action-row">${icon('download')}<div class="setting-copy"><strong>Export settings</strong><span>Download a backup of your preferences.</span></div>${button('Export', 'small', 'toast-export')}</div>
            <div class="action-row">${icon('upload')}<div class="setting-copy"><strong>Import settings</strong><span>Restore a settings backup from this device.</span></div>${button('Import', 'small', 'toast-import')}</div>
          </div><div class="divider"></div><div class="card-title-row"><div class="setting-copy"><strong>Clear all chats</strong><span>Remove conversations stored on this device.</span></div>${button('Clear chats', 'small danger', 'confirm-clear')}</div>`))}
          ${section('About DORAI AI', card(`<div class="card-title-row"><div><h3 class="card-title">DORAI AI</h3><p class="card-description">Your private, local-first AI workspace.</p></div>${badge('v1.8.4', 'neutral')}</div><div class="divider"></div><div class="card-title-row"><span class="card-description">Configured providers</span><strong style="font-size:10px">2</strong></div>`))}
          ${section('Security', `<div class="notice">${icon('shield')}<span>Credentials are encrypted at rest. Export files contain secrets only when you explicitly include them.</span></div>`)}
        </div>
      </div>`,
  };

  let activeCategory = 'general';
  const categoryRail = document.getElementById('categoryRail');
  const categoryNav = document.getElementById('categoryNav');
  const mobileCategories = document.getElementById('mobileCategories');
  const detailContent = document.getElementById('detailContent');
  const detailPane = document.getElementById('detailPane');
  const toast = document.getElementById('toast');
  const modalLayer = document.getElementById('modalLayer');
  let toastTimer;

  function categoryButton(category, mobile = false) {
    if (mobile) return `<button class="mobile-category-button ${category.id === activeCategory ? 'active' : ''}" type="button" data-category="${category.id}">${icon(category.icon)}${category.title}</button>`;
    return `<button class="category-link ${category.id === activeCategory ? 'active' : ''}" type="button" data-category="${category.id}" ${category.id === activeCategory ? 'aria-current="page"' : ''}><span class="category-icon">${icon(category.icon)}</span><span>${category.title}</span></button>`;
  }

  function renderNavigation() {
    categoryNav.innerHTML = categories.map((category) => categoryButton(category)).join('');
    mobileCategories.innerHTML = categories.map((category) => categoryButton(category, true)).join('');
  }

  function render() {
    const category = categories.find((item) => item.id === activeCategory) || categories[0];
    detailContent.innerHTML = `
      <header class="detail-header">
        <span class="detail-icon">${icon(category.icon)}</span>
        <div class="detail-copy"><h1>${category.title}</h1><p>${category.description}</p></div>
        <div class="detail-actions">${activeCategory === 'providers' ? button('Add provider', 'small primary', 'toast-provider', 'plus') : ''}</div>
      </header>
      ${renderers[activeCategory]()}`;
    renderNavigation();
    detailPane.scrollTop = 0;
    if (window.matchMedia('(max-width: 780px)').matches) categoryRail.classList.remove('open');
  }

  function showToast(message) {
    toast.textContent = message;
    toast.classList.add('visible');
    clearTimeout(toastTimer);
    toastTimer = setTimeout(() => toast.classList.remove('visible'), 2600);
  }

  function openModal(title, message, confirmLabel, action) {
    modalLayer.innerHTML = `<section class="modal" role="dialog" aria-modal="true" aria-labelledby="modalTitle"><h2 id="modalTitle">${title}</h2><p>${message}</p><div class="modal-actions"><button class="button" data-modal-close>Cancel</button><button class="button danger" data-modal-confirm="${action}">${confirmLabel}</button></div></section>`;
    modalLayer.hidden = false;
    modalLayer.querySelector('[data-modal-close]').focus();
  }

  document.addEventListener('click', (event) => {
    const categoryButtonEl = event.target.closest('[data-category]');
    if (categoryButtonEl) {
      activeCategory = categoryButtonEl.dataset.category;
      render();
      return;
    }

    const switchEl = event.target.closest('.switch');
    if (switchEl) {
      const checked = switchEl.getAttribute('aria-checked') === 'true';
      switchEl.setAttribute('aria-checked', String(!checked));
      if (switchEl.getAttribute('aria-label') === 'Local-only storage') showToast(!checked ? 'Local-only storage enabled.' : 'Cloud sync can now be configured.');
      return;
    }

    const segment = event.target.closest('[data-segment]');
    if (segment) {
      segment.parentElement.querySelectorAll('.segment').forEach((buttonEl) => {
        const selected = buttonEl === segment;
        buttonEl.classList.toggle('active', selected);
        buttonEl.setAttribute('aria-pressed', String(selected));
      });
      showToast(`${segment.dataset.segment}: ${segment.textContent.trim()}`);
      return;
    }

    const choice = event.target.closest('[data-choice]');
    if (choice) {
      choice.parentElement.querySelectorAll('[data-choice]').forEach((buttonEl) => buttonEl.classList.toggle('active', buttonEl === choice));
      showToast(`${choice.textContent.trim()} selected.`);
      return;
    }

    const themeChoice = event.target.closest('[data-theme-choice]');
    if (themeChoice) {
      document.querySelectorAll('.theme-tile').forEach((buttonEl) => {
        const selected = buttonEl === themeChoice;
        buttonEl.classList.toggle('selected', selected);
        buttonEl.setAttribute('aria-pressed', String(selected));
        buttonEl.querySelector('.selected-check')?.remove();
        if (selected) buttonEl.insertAdjacentHTML('beforeend', `<span class="selected-check">${icon('check')}</span>`);
      });
      showToast(`${themeChoice.dataset.themeChoice} theme selected.`);
      return;
    }

    const actionEl = event.target.closest('[data-action]');
    if (actionEl) {
      const action = actionEl.dataset.action;
      if (action === 'confirm-clear') openModal('Clear all chats?', 'This removes conversations stored on this device. This action cannot be undone.', 'Clear chats', 'clear-chats');
      else if (action === 'modal-add-mcp') openModal('Add an MCP server', 'A connector lets the agent access tools from a service you choose.', 'Continue', 'add-mcp');
      else if (action === 'select-repo') { showToast(`${actionEl.dataset.repo} selected for the workspace.`); }
      else {
        const messages = {
          'toast-check': 'Checking for updates…', 'toast-save': 'Agent instructions saved.', 'toast-tasks': 'Scheduled task manager opened.',
          'toast-edit': 'Provider settings opened.', 'toast-local': 'Local model manager opened.', 'toast-provider': 'Provider catalog opened.',
          'toast-sponsor': 'Thanks for supporting local-first AI.', 'toast-request': 'Integration request page opened.',
          'toast-filter': 'Connector filters opened.', 'toast-test': 'Connector test completed successfully.', 'toast-connector': 'Connector added to your list.',
          'toast-github': 'GitHub sign-in flow started.', 'toast-repos': 'Repository list refreshed.', 'toast-clone': 'Project clone queued.',
          'toast-sign-in': 'Sign-in options are ready.', 'toast-export': 'Settings export prepared.', 'toast-import': 'Choose a settings backup to import.',
        };
        showToast(messages[action] || 'Action ready.');
      }
      return;
    }

    if (event.target.closest('[data-modal-close]')) { modalLayer.hidden = true; return; }
    const confirmEl = event.target.closest('[data-modal-confirm]');
    if (confirmEl) {
      modalLayer.hidden = true;
      showToast(confirmEl.dataset.modalConfirm === 'clear-chats' ? 'Chats cleared in this prototype.' : 'Connector setup started.');
      return;
    }
  });

  document.addEventListener('input', (event) => {
    if (event.target.matches('.range-track')) {
      const output = event.target.closest('.range-row').querySelector('.range-value');
      output.textContent = `${event.target.value}%`;
    }
    if (event.target.id === 'connectorSearch') {
      const query = event.target.value.trim().toLowerCase();
      document.querySelectorAll('.connector-row').forEach((item) => {
        item.hidden = !item.dataset.search.includes(query);
      });
    }
  });

  document.getElementById('mobileMenuButton').addEventListener('click', (event) => {
    const opened = categoryRail.classList.toggle('open');
    event.currentTarget.setAttribute('aria-expanded', String(opened));
  });
  document.getElementById('closeCategoryRail').addEventListener('click', () => {
    categoryRail.classList.remove('open');
    document.getElementById('mobileMenuButton').setAttribute('aria-expanded', 'false');
  });
  document.getElementById('themeButton').addEventListener('click', (event) => {
    const root = document.documentElement;
    const light = root.dataset.theme !== 'light';
    root.dataset.theme = light ? 'light' : 'dark';
    event.currentTarget.setAttribute('aria-label', light ? 'Switch to dark theme' : 'Switch to light theme');
    event.currentTarget.innerHTML = icon(light ? 'moon' : 'sun');
  });

  render();
})();
