export function isoToLocalInput(iso: string | null | undefined): string {
  if (!iso) return "";
  const d = new Date(iso);
  if (Number.isNaN(d.getTime())) return iso.slice(0, 16);
  const pad = (n: number) => String(n).padStart(2, "0");
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}T${pad(d.getHours())}:${pad(d.getMinutes())}`;
}

export function localInputToIso(local: string): string {
  if (!local) return local;
  if (/T\d{2}:\d{2}$/.test(local)) return `${local}:00+08:00`;
  if (/T\d{2}:\d{2}:\d{2}$/.test(local)) return `${local}+08:00`;
  return local;
}
