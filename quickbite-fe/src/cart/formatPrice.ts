export function formatPrice(minor: number, currency: string) {
  const formatter = new Intl.NumberFormat('en', { style: 'currency', currency })
  const fractionDigits = formatter.resolvedOptions().maximumFractionDigits
  if (fractionDigits === undefined) throw new Error(`Unknown currency precision: ${currency}`)
  return formatter.format(minor / 10 ** fractionDigits)
}
