import React, { useEffect, useRef, useState } from 'react';
import { createRoot } from 'react-dom/client';
import './style.css';

const euro = new Intl.NumberFormat('de-DE', { style: 'currency', currency: 'EUR' });
const date = new Intl.DateTimeFormat('de-DE', { dateStyle: 'medium', timeStyle: 'short', timeZone: 'Europe/Berlin' });
const money = cents => euro.format(cents / 100);
const accountLabel = id => id === 'savings' ? 'Tagesgeld' : 'Girokonto';
const demoCards = { girocard: 'Demo-Girocard', debit: 'Virtuelle Demo-Debitkarte' };
const passwordHint = 'Mindestens 12 Zeichen mit Groß- und Kleinbuchstaben, einer Ziffer und einem Sonderzeichen.';
const passwordStrengthLabels = ['Noch kein Passwort', 'Schwach', 'Mittel', 'Stark'];

function passwordStrength(password) {
  if (!password) return 0;
  const length = Array.from(password).length;
  if (length < 12 || !/\p{Uppercase}/u.test(password) || !/\p{Lowercase}/u.test(password)
    || !/\p{Nd}/u.test(password) || !/[\p{P}\p{S}]/u.test(password)
    || new TextEncoder().encode(password).length > 72) return 1;
  return length >= 16 ? 3 : 2;
}
const statusLabel = { PENDING: 'Ausstehend', BOOKED: 'Gebucht', REJECTED: 'Abgelehnt', EXPIRED: 'Abgelaufen' };
const payeeLabel = { MATCH: 'Name und IBAN stimmen überein.', CLOSE_MATCH: 'Der Name weicht geringfügig ab.',
  NO_MATCH: 'Name und IBAN stimmen nicht überein.', UNAVAILABLE: 'Empfängerüberprüfung derzeit nicht möglich.',
  INTERNAL: 'Umbuchung zwischen eigenen Konten.' };

async function api(url, options) {
  const response = await fetch(url, options);
  if (!response.ok) {
    const body = await response.json().catch(() => ({}));
    throw new Error(body.message || ({ 401: 'Bitte melden Sie sich mit gültigen Zugangsdaten an.',
      403: 'Diese Aktion ist für Ihre Sitzung nicht verfügbar.' })[response.status] || 'Der Vorgang konnte nicht abgeschlossen werden.');
  }
  return response.status === 204 ? null : response.json();
}

function post(url, session, data, form = false) {
  return api(url, {
    method: 'POST',
    headers: { [session.csrfHeader]: session.csrfToken,
      'Content-Type': form ? 'application/x-www-form-urlencoded' : 'application/json' },
    body: form ? new URLSearchParams(data) : JSON.stringify(data)
  });
}

function App() {
  const [session, setSession] = useState();
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);
  const [showPassword, setShowPassword] = useState(false);
  const [registering, setRegistering] = useState(false);
  const [strength, setStrength] = useState(0);
  async function load() { setSession(await api('/api/session')); }
  useEffect(() => { load().catch(e => setError(e.message)); }, []);

  async function login(event) {
    event.preventDefault();
    const form = Object.fromEntries(new FormData(event.currentTarget));
    if (registering && passwordStrength(form.password) < 2) {
      setError(new TextEncoder().encode(form.password).length > 72
        ? 'Das Passwort darf höchstens 72 UTF-8-Bytes lang sein.' : passwordHint);
      return;
    }
    setShowPassword(false);
    setBusy(true);
    setError('');
    try {
      if (registering) {
        await post('/api/register', session, form);
        setRegistering(false);
        setStrength(0);
      }
      await post('/api/login', session, form, true);
      await load();
    } catch (e) { setError(e.message); }
    finally { setBusy(false); }
  }

  async function logout() {
    try {
      await post('/api/logout', session, {});
      setError('');
      await load();
    } catch (e) { setError(e.message); }
  }

  const signedIn = session?.role === 'CUSTOMER';
  return <>
    <header><div className="shell bar">
      <a className="brand" href="/">Your<span>Bank</span></a>
      <span className="product">Online-Banking</span>
      {session?.role && <button className="secondary" onClick={logout}>Abmelden</button>}
    </div></header>
    <main className="shell">
      {error && <p className="message warning" role="alert">{error}</p>}
      {signedIn ? (session.needsCard ? <CardLink session={session} onLinked={load}/> : <Banking session={session}/>) :
        <section className="login">
          <div className="login-hero">
            <p className="eyebrow">YOURBANK DEMO</p>
            <h1>Ihre Finanzen im Überblick.</h1>
            <p>Girokonto, Tagesgeld und Zahlungsverkehr in einem Zugang.</p>
          </div>
          <div className="panel signin">
            <h2>{registering ? 'Demokonto erstellen' : 'Zum Online-Banking'}</h2>
            {session?.role ? <p>Melden Sie sich ab, um sich mit einem Kundenkonto anzumelden.</p> :
              <form key={registering ? 'register' : 'login'} onSubmit={login}>
                {registering && <p className="muted">Verwenden Sie einen erfundenen Anmeldenamen und ein eigenes Demo-Passwort.</p>}
                <label>Anmeldename
                  <input name="username" required autoComplete="username"
                    pattern={registering ? '[A-Za-z0-9][A-Za-z0-9._\\-]{2,19}' : undefined}
                    title={registering ? '3 bis 20 Zeichen: Buchstaben, Ziffern, Punkt, Unterstrich oder Bindestrich' : undefined}/>
                </label>
                <div className="password-field">
                  <label htmlFor="login-password">Passwort</label>
                  <div className="password-input">
                    <input id="login-password" name="password" type={showPassword ? 'text' : 'password'}
                      required autoComplete={registering ? 'new-password' : 'current-password'}
                      minLength={registering ? 12 : undefined} spellCheck={false} autoCapitalize="none"
                      aria-describedby={registering ? 'registration-password-hint password-strength-label' : undefined}
                      onChange={registering ? event => setStrength(passwordStrength(event.target.value)) : undefined}/>
                    <button type="button" className="password-toggle" aria-controls="login-password"
                      aria-label={showPassword ? 'Passwort ausblenden' : 'Passwort anzeigen'}
                      onClick={() => setShowPassword(visible => !visible)}>
                      <svg aria-hidden="true" width="20" height="20" viewBox="0 0 24 24"
                        fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round">
                        <path d="M2 12s3.6-6 10-6 10 6 10 6-3.6 6-10 6S2 12 2 12Z"/>
                        <circle cx="12" cy="12" r="2.5"/>
                        {showPassword && <path d="M3 3l18 18"/>}
                      </svg>
                    </button>
                  </div>
                </div>
                {registering && <div className="password-strength" data-strength={strength}>
                  <span id="password-strength-label" aria-live="polite">
                    Passwortstärke · {passwordStrengthLabels[strength]}
                  </span>
                  <div className="password-strength-bar" aria-hidden="true"><span/></div>
                  <small id="registration-password-hint">{passwordHint}</small>
                </div>}
                <button disabled={!session || busy}>{registering ? 'Registrieren und anmelden' : 'Anmelden'}</button>
                <button type="button" className="secondary" disabled={busy} onClick={() => {
                  setError('');
                  setShowPassword(false);
                  setStrength(0);
                  setRegistering(current => !current);
                }}>{registering ? 'Zur Anmeldung' : 'Demokonto erstellen'}</button>
              </form>}
          </div>
        </section>}
    </main>
    <footer className="shell"><span>Portfolio-Projekt · Fiktive Kontodaten</span></footer>
  </>;
}

function CardLink({ session, onLinked }) {
  const [selected, setSelected] = useState('');
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);

  async function link(event) {
    event.preventDefault();
    setBusy(true);
    setError('');
    try {
      await post('/api/cards/link', session, { card: selected });
      await onLinked();
    } catch (e) {
      setError(e.message);
    } finally {
      setBusy(false);
    }
  }

  return <section className="panel card-setup" aria-labelledby="card-setup-heading">
    <h1 id="card-setup-heading">Demokarte verknüpfen</h1>
    <p>Wählen Sie eine Karte für Ihr Demo-Girokonto. Sie benötigen keine echten Kartendaten.</p>
    <form onSubmit={link}>
      <fieldset disabled={busy}>
        <legend>Verfügbare Demokarten</legend>
        {Object.entries(demoCards).map(([id, label]) => <label className="demo-card" key={id}>
          <input type="radio" name="card" value={id} checked={selected === id}
            onChange={() => setSelected(id)}/>
          {label}
        </label>)}
      </fieldset>
      {error && <p className="message warning" role="alert">{error}</p>}
      <button disabled={!selected || busy}>Karte verknüpfen</button>
    </form>
  </section>;
}

function Banking({ session }) {
  const [tab, setTab] = useState('Konten');
  const [selected, setSelected] = useState('giro');
  const [dashboard, setDashboard] = useState();
  const [items, setItems] = useState([]);
  const [orders, setOrders] = useState([]);
  const [notice, setNotice] = useState('');
  const [error, setError] = useState('');
  const [filter, setFilter] = useState('all');
  const [search, setSearch] = useState('');

  useEffect(() => {
    let current = true;
    async function refresh() {
      try {
        const [summary, bookings, payments] = await Promise.all([
          api('/api/banking/dashboard'), api('/api/banking/accounts/' + selected + '/transactions'), api('/api/banking/orders')
        ]);
        if (current) { setDashboard(summary); setItems(bookings); setOrders(payments); setError(''); }
      } catch (e) { if (current) setError(e.message); }
    }
    refresh();
    const timer = setInterval(refresh, 4000);
    return () => { current = false; clearInterval(timer); };
  }, [selected]);

  const shown = items.filter(item => {
    const matchesSign = filter === 'all' || (filter === 'in' ? item.cents > 0 : item.cents < 0);
    return matchesSign && (item.description + ' ' + item.reference).toLocaleLowerCase('de-DE')
      .includes(search.trim().toLocaleLowerCase('de-DE'));
  });

  return <>
    <div className="heading">
      <div>
        <p className="eyebrow">PRIVATKUNDEN</p>
        <h1>Hallo, {session.username === 'mara.klein' ? 'Mara' : session.username}.</h1>
        {session.linkedCard && <p className="muted">Verknüpfte Karte · {demoCards[session.linkedCard]}</p>}
      </div>
      <button onClick={() => setTab('Überweisen')}>Überweisung starten ↗</button>
    </div>
    <nav aria-label="Banking" className="tabs">
      {['Konten', 'Überweisen', 'Aufträge'].map(page => <button key={page} aria-current={page === tab ? 'page' : undefined}
        onClick={() => { setTab(page); setNotice(''); }}>{page}</button>)}
    </nav>
    {notice && <p role="status" className="message ok">{notice}</p>}
    {error && <p role="alert" className="message warning">{error}</p>}
    {tab === 'Konten' && <>
      <div className="accounts">
        {dashboard?.accounts.map(account => <button className={'account ' + account.id} key={account.id}
          aria-pressed={selected === account.id} onClick={() => {
            if (selected !== account.id) { setItems([]); setSelected(account.id); }
          }}>
          <span>{account.label}</span><strong>{money(account.balance)}</strong>
          <small>{selected === account.id ? 'Umsätze ausgewählt' : 'Umsätze anzeigen'}</small>
        </button>)}
      </div>
      {session.card && <section className="panel personal-card" aria-labelledby="personal-card-heading">
        <h2 id="personal-card-heading">Meine Karte</h2>
        <dl>
          <div><dt>Karteninhaberin</dt><dd>{session.card.holder}</dd></div>
          <div><dt>Kartentyp</dt><dd>{session.card.product}</dd></div>
          <div><dt>Kartennummer</dt><dd>•••• {session.card.lastFour}</dd></div>
          <div><dt>Verknüpftes Konto</dt><dd>{accountLabel(session.card.account)}</dd></div>
        </dl>
      </section>}
      <section className="panel">
        <div className="heading compact"><h2>Umsätze · {accountLabel(selected)}</h2>
          <a href={'/api/banking/accounts/' + selected + '/export'}>CSV exportieren ↓</a></div>
        <div className="filters">
          <label>Suche<input type="search" value={search} onChange={event => setSearch(event.target.value)} placeholder="Name oder Verwendungszweck"/></label>
          <label>Buchungsart<select value={filter} onChange={event => setFilter(event.target.value)}>
            <option value="all">Alle</option><option value="in">Eingänge</option><option value="out">Ausgänge</option>
          </select></label>
        </div>
        <ul className="list">
          {shown.map(item => <li key={item.id}>
            <span className="direction" aria-hidden="true">{item.cents > 0 ? '↙' : '↗'}</span>
            <div><strong>{item.description}</strong><small>{date.format(new Date(item.bookedAt))}{item.reference && ' · ' + item.reference}</small></div>
            <strong className={item.cents > 0 ? 'positive' : ''}>{money(item.cents)}</strong>
          </li>)}
          {!shown.length && <li>Keine passenden Umsätze.</li>}
        </ul>
      </section>
    </>}
    {tab === 'Überweisen' && <OrderForm session={session} remaining={dashboard?.remainingLimit} onSent={() => {
      setTab('Aufträge');
      setNotice('Die Überweisung wurde gebucht.');
    }}/>}
    {tab === 'Aufträge' && <section className="panel">
      <div className="heading compact"><h2>Zahlungsaufträge</h2></div>
      <ul className="list orders">
        {orders.map(order => <li key={order.id}><div>
          <strong>{order.recipient}</strong><small>{date.format(new Date(order.createdAt))} · {order.reference || accountLabel(order.from)}</small>
        </div><span className="badge" data-status={order.status}>{statusLabel[order.status]}</span><strong>{money(order.cents)}</strong></li>)}
        {!orders.length && <li>Keine Aufträge vorhanden.</li>}
      </ul>
    </section>}
  </>;
}

const emptyDraft = { type: 'sepa', from: 'giro', recipient: '', iban: '', reference: '', amount: '' };

function OrderForm({ session, remaining, onSent }) {
  const [fields, setFields] = useState(emptyDraft);
  const [review, setReview] = useState(null);
  const [ack, setAck] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const requestKey = useRef(null);
  const internal = fields.type === 'internal';
  function change(event) {
    const { name, value } = event.target;
    setFields(previous => ({ ...previous, [name]: value, ...(name === 'type' ? { from: 'giro' } : {}) }));
    setReview(null);
    setAck(false);
    requestKey.current = null;
  }

  async function submit(event) {
    event.preventDefault();
    setError('');
    setBusy(true);
    try {
      const decimal = fields.amount.trim().replace(',', '.');
      if (!/^[0-9]{1,6}(\.[0-9]{1,2})?$/.test(decimal)) throw new Error('Bitte einen gültigen Betrag eingeben.');
      const [whole, fraction = ''] = decimal.split('.');
      const cents = Number(whole) * 100 + Number(fraction.padEnd(2, '0'));
      if (cents <= 0) throw new Error('Der Betrag muss größer als 0 sein.');
      if (!review) {
        const result = internal ? { result: 'INTERNAL' } :
          await post('/api/banking/payee-check', session, { iban: fields.iban, recipient: fields.recipient });
        setReview(result);
        return;
      }
      requestKey.current ??= crypto.randomUUID();
      await post('/api/banking/orders', session, {
        requestKey: requestKey.current, from: fields.from, to: internal ? (fields.from === 'giro' ? 'savings' : 'giro') : null,
        recipient: fields.recipient, iban: fields.iban, reference: fields.reference, cents, acknowledged: ack
      });
      onSent();
    } catch (e) { setError(e.message); }
    finally { setBusy(false); }
  }

  const requiresAck = review && !['MATCH', 'INTERNAL'].includes(review.result);
  return <section className="panel transfer">
    <div className="heading compact"><h2>Neuer Zahlungsauftrag</h2>
      {!internal && remaining != null && <span className="muted">Tageslimit verfügbar · {money(remaining)}</span>}</div>
    <form onSubmit={submit}>
      <fieldset disabled={busy}>
        <label>Auftragsart<select name="type" value={fields.type} onChange={change}><option value="sepa">SEPA-Überweisung · Demo</option>
          <option value="internal">Umbuchung zwischen eigenen Konten</option></select></label>
        <label>Auftraggeberkonto<select name="from" value={fields.from} onChange={change}><option value="giro">Girokonto</option>
          {internal && <option value="savings">Tagesgeld</option>}</select></label>
        {internal ? <p>Zielkonto: {accountLabel(fields.from === 'giro' ? 'savings' : 'giro')}</p> : <>
          <label>Empfänger<input required minLength={2} maxLength={100} name="recipient" value={fields.recipient} onChange={change}/></label>
          <label>IBAN<input required maxLength={32} name="iban" value={fields.iban} onChange={change}/></label>
        </>}
        <label>Betrag in EUR<input required name="amount" inputMode="decimal" value={fields.amount} onChange={change} placeholder="0,00"/></label>
        <label>Verwendungszweck<input name="reference" maxLength={140} value={fields.reference} onChange={change}/></label>
        {review && <div className={'message ' + (requiresAck ? 'warning' : 'ok')} role="status">
          {payeeLabel[review.result]} {review.suggestedName && 'Hinterlegter Name: ' + review.suggestedName + '.'}
          {requiresAck && <label className="checkbox"><input type="checkbox" checked={ack} onChange={e => setAck(e.target.checked)}/> Hinweis gelesen</label>}
        </div>}
      </fieldset>
      {error && <p className="message warning" role="alert">{error}</p>}
      <button disabled={busy || (requiresAck && !ack)}>{review ? 'Überweisung bestätigen' : 'Auftrag prüfen'}</button>
    </form>
  </section>;
}

createRoot(document.getElementById('root')).render(<App/>);
