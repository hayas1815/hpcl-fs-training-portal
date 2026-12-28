// Date and display formatting helpers shared by all pages.

const MONTHS = ['Jan', 'Feb', 'Mar', 'Apr', 'May', 'Jun', 'Jul', 'Aug', 'Sep', 'Oct', 'Nov', 'Dec'];

/** Formats an ISO date (yyyy-MM-dd) as "25 Dec 2026". */
export function fmtDate(iso) {
  if (!iso) return '—';
  const [y, m, d] = iso.split('-').map(Number);
  if (!y || !m || !d) return iso;
  return `${String(d).padStart(2, '0')} ${MONTHS[m - 1]} ${y}`;
}

export function fmtDateTime(value) {
  if (!value) return '—';
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return value;
  const day = String(date.getDate()).padStart(2, '0');
  return `${day} ${MONTHS[date.getMonth()]} ${date.getFullYear()}, ${String(date.getHours()).padStart(2, '0')}:${String(date.getMinutes()).padStart(2, '0')}`;
}

export function toISO(date) {
  const y = date.getFullYear();
  const m = String(date.getMonth() + 1).padStart(2, '0');
  const d = String(date.getDate()).padStart(2, '0');
  return `${y}-${m}-${d}`;
}

export function todayISO() {
  return toISO(new Date());
}

export function addDaysISO(iso, days) {
  const [y, m, d] = iso.split('-').map(Number);
  const date = new Date(y, m - 1, d);
  date.setDate(date.getDate() + days);
  return toISO(date);
}

export function addMonthsISO(iso, months) {
  const [y, m, d] = iso.split('-').map(Number);
  const date = new Date(y, m - 1 + months, 1);
  const lastDay = new Date(date.getFullYear(), date.getMonth() + 1, 0).getDate();
  date.setDate(Math.min(d, lastDay));
  return toISO(date);
}

/** Session status derived from its dates. */
export function sessionPhase(session) {
  const today = todayISO();
  if (session.dateFrom > today) return 'upcoming';
  if (session.dateTo < today) return 'completed';
  return 'ongoing';
}

export function phaseLabel(phase) {
  return { upcoming: 'Upcoming', ongoing: 'Ongoing', completed: 'Completed' }[phase] || phase;
}

export function durationDays(duration) {
  const n = parseInt(String(duration || '').trim().split(/\s+/)[0], 10);
  return Number.isFinite(n) ? n : 1;
}

export function statusLabel(status) {
  switch (status) {
    case 'PRESENT': return 'Present';
    case 'ABSENT': return 'Absent';
    case 'AWAITING_ASSESSMENT': return 'Awaiting assessment';
    default: return status || '—';
  }
}

/** "24" -> "2 years", "36" -> "3 years", "6" -> "6 months". */
export function frequencyLabel(months) {
  if (!months) return '—';
  if (months % 12 === 0) {
    const years = months / 12;
    return `${years} year${years === 1 ? '' : 's'}`;
  }
  return `${months} month${months === 1 ? '' : 's'}`;
}

export function pluralize(n, singular, plural) {
  return `${n} ${n === 1 ? singular : plural || `${singular}s`}`;
}

export function initials(name) {
  if (!name) return '?';
  return name.split(/\s+/).filter(Boolean).slice(0, 2).map((p) => p[0].toUpperCase()).join('');
}

export function titleCase(value) {
  if (!value) return '';
  return value.charAt(0).toUpperCase() + value.slice(1);
}

/**
 * Employee-number search inputs are limited to 8 digits. When the text starts with a
 * digit only digits are kept (capped at 8); name searches are left untouched.
 */
export function limitEmpSearch(value) {
  const raw = value == null ? '' : String(value);
  if (/^\s*\d/.test(raw)) {
    return raw.replace(/\D/g, '').slice(0, 8);
  }
  return raw;
}
