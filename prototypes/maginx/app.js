(() => {
  const names = { build: 'Website studio', chat: 'Chat', terminal: 'MAGIN X Terminal', settings: 'Settings', owner: 'Owner console', brain: 'AI Brain' };
  const navigate = page => {
    if (!(page in names)) page = 'build';
    document.querySelectorAll('.page').forEach(el => el.classList.toggle('active', el.id === `page-${page}`));
    document.querySelectorAll('[data-page]').forEach(el => {
      const active = el.dataset.page === page;
      el.classList.toggle('active', active);
      if (el.closest('nav')) { if (active) el.setAttribute('aria-current', 'page'); else el.removeAttribute('aria-current'); }
    });
    document.querySelector('#page-name').textContent = names[page];
    window.scrollTo(0, 0);
  };
  document.querySelectorAll('[data-page]').forEach(el => el.addEventListener('click', () => {
    const hash = `#${el.dataset.page}`;
    if (location.hash === hash) navigate(el.dataset.page); else location.hash = hash;
  }));
  window.addEventListener('hashchange', () => navigate(location.hash.slice(1)));
  navigate(location.hash.slice(1));
  document.querySelectorAll('[data-prompt]').forEach(button => button.addEventListener('click', () => {
    const input = document.querySelector('#message');
    input.value = button.dataset.prompt;
    input.focus();
    input.setSelectionRange(input.value.length, input.value.length);
  }));
  document.querySelector('#composer').addEventListener('submit', event => {
    event.preventDefault();
    document.querySelector('#chat-notice').textContent = 'This is an interface preview: messages are not sent and no AI is connected.';
  });
  document.querySelectorAll('.toggle').forEach(button => button.addEventListener('click', () => {
    const checked = button.getAttribute('aria-checked') !== 'true';
    button.setAttribute('aria-checked', String(checked));
    button.classList.toggle('on', checked);
  }));
  let toastTimer;
  function toast(message) {
    const el = document.querySelector('#toast');
    el.textContent = message; el.classList.add('show'); clearTimeout(toastTimer);
    toastTimer = setTimeout(() => el.classList.remove('show'), 4000);
  }
  document.querySelector('#build-preview-action').addEventListener('click', () => toast('AI website generation is not connected in this preview. Try a downloadable starter below.'));
  document.querySelectorAll('[data-terminal-tool]').forEach(button => button.addEventListener('click', () => toast(`${button.dataset.terminalTool} is a design preview; no terminal action was run.`)));
  document.querySelector('#google-preview').addEventListener('click', () => toast('Google sign-in is not connected in this preview.'));
  const dialog = document.querySelector('#feedback-dialog');
  document.querySelectorAll('[data-feedback]').forEach(button => button.addEventListener('click', () => {
    const bug = button.dataset.feedback === 'bug';
    document.querySelector('#dialog-title').textContent = bug ? 'Report a bug.' : 'Share an idea.';
    document.querySelector('#feedback-label').textContent = bug ? 'What happened? What were you doing?' : 'What would you like to see?';
    document.querySelector('#feedback-text').value = '';
    document.querySelector('#feedback-notice').textContent = '';
    dialog.showModal();
  }));
  document.querySelectorAll('.close-dialog,.cancel-dialog').forEach(button => button.addEventListener('click', () => dialog.close()));
  document.querySelector('#feedback-form').addEventListener('submit', event => {
    event.preventDefault();
    const body = document.querySelector('#feedback-text').value.trim();
    document.querySelector('#feedback-notice').textContent = body.length < 2 ? 'Please enter at least two characters.' : 'Preview complete. Nothing was sent or saved.';
  });
})();
