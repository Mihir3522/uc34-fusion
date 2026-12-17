/** Product mark: three sensor streams fused into one signal. Original artwork; replace public/logo.svg and this file to rebrand. */
export default function Logo({ size = 34 }: { size?: number }) {
  return (
    <svg width={size} height={size} viewBox="0 0 48 48" role="img" aria-label="Equipment Intelligence">
      <rect width="48" height="48" rx="11" fill="#0e1a2b" />
      <path d="M24 5.5 40 14.75v18.5L24 42.5 8 33.25v-18.5z" fill="none" stroke="#2b4a73" strokeWidth="1.5" />
      <g fill="none" strokeWidth="2.6" strokeLinecap="round" strokeLinejoin="round">
        <path d="M12 16.5h6.5L25 24" stroke="#338ced" />
        <path d="M12 24h13" stroke="#00a888" />
        <path d="M12 31.5h6.5L25 24" stroke="#e76624" />
        <path d="M25 24h8" stroke="#ffffff" />
      </g>
      <circle cx="35" cy="24" r="3.4" fill="#ffffff" />
    </svg>
  );
}
