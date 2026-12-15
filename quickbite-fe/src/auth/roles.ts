export function hasRealmRole(accessToken: string | undefined, role: string): boolean {
  if (!accessToken) return false
  try {
    const payload = accessToken.split('.')[1]
    if (!payload) return false
    const encoded = payload.replace(/-/g, '+').replace(/_/g, '/')
    const claims: unknown = JSON.parse(atob(encoded.padEnd(Math.ceil(encoded.length / 4) * 4, '=')))
    if (typeof claims !== 'object' || claims === null || !('realm_access' in claims)) return false
    const access = claims.realm_access
    return typeof access === 'object' && access !== null && 'roles' in access &&
      Array.isArray(access.roles) && access.roles.includes(role)
  } catch {
    // Navigation hints only; the API validates the signed token and enforces authorization.
    return false
  }
}
