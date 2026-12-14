import { initializeApp, getApps, type FirebaseApp } from 'firebase/app'
import {
  GoogleAuthProvider,
  createUserWithEmailAndPassword,
  getAuth,
  onAuthStateChanged,
  signInWithEmailAndPassword,
  signInWithPopup,
  signOut,
  type Auth,
  type User,
} from 'firebase/auth'

type FirebaseWebConfig = {
  apiKey: string
  authDomain: string
  projectId: string
  appId: string
}

function readWebConfig(): FirebaseWebConfig | null {
  const apiKey = (import.meta.env.VITE_FIREBASE_API_KEY ?? '').trim()
  const authDomain = (import.meta.env.VITE_FIREBASE_AUTH_DOMAIN ?? '').trim()
  const projectId = (import.meta.env.VITE_FIREBASE_PROJECT_ID ?? '').trim()
  const appId = (import.meta.env.VITE_FIREBASE_APP_ID ?? '').trim()
  if (!apiKey || !authDomain || !projectId || !appId) {
    return null
  }
  return { apiKey, authDomain, projectId, appId }
}

let cachedAuth: Auth | null = null

export function isFirebaseConfigured(): boolean {
  return readWebConfig() !== null
}

function getFirebaseAuth(): Auth | null {
  if (cachedAuth) return cachedAuth
  const config = readWebConfig()
  if (!config) return null
  const app: FirebaseApp = getApps().length > 0 ? getApps()[0] : initializeApp(config)
  cachedAuth = getAuth(app)
  return cachedAuth
}

export function subscribeAuth(callback: (user: User | null) => void): () => void {
  const auth = getFirebaseAuth()
  if (!auth) {
    callback(null)
    return () => {}
  }
  return onAuthStateChanged(auth, callback)
}

export async function getFirebaseIdToken(forceRefresh = false): Promise<string | null> {
  const auth = getFirebaseAuth()
  const user = auth?.currentUser
  if (!user) return null
  return user.getIdToken(forceRefresh)
}

export async function signInWithEmail(email: string, password: string): Promise<User> {
  const auth = getFirebaseAuth()
  if (!auth) throw new Error('Firebase Web configuration is missing.')
  const credential = await signInWithEmailAndPassword(auth, email.trim(), password)
  return credential.user
}

export async function registerWithEmail(email: string, password: string): Promise<User> {
  const auth = getFirebaseAuth()
  if (!auth) throw new Error('Firebase Web configuration is missing.')
  const credential = await createUserWithEmailAndPassword(auth, email.trim(), password)
  return credential.user
}

export async function signInWithGooglePopup(): Promise<User> {
  const auth = getFirebaseAuth()
  if (!auth) throw new Error('Firebase Web configuration is missing.')
  const provider = new GoogleAuthProvider()
  const credential = await signInWithPopup(auth, provider)
  return credential.user
}

export async function signOutFirebase(): Promise<void> {
  const auth = getFirebaseAuth()
  if (!auth) return
  await signOut(auth)
}

export function formatFirebaseAuthError(error: unknown): string {
  const code =
    typeof error === 'object' && error !== null && 'code' in error
      ? String((error as { code?: unknown }).code)
      : ''
  switch (code) {
    case 'auth/invalid-email':
      return 'Enter a valid email address.'
    case 'auth/invalid-credential':
    case 'auth/wrong-password':
    case 'auth/user-not-found':
      return 'Email or password is incorrect.'
    case 'auth/email-already-in-use':
      return 'An account already exists for this email.'
    case 'auth/weak-password':
      return 'Password must be at least 6 characters.'
    case 'auth/too-many-requests':
      return 'Too many sign-in attempts. Wait before trying again.'
    case 'auth/network-request-failed':
      return 'Could not reach Firebase Authentication. Check your network connection.'
    case 'auth/popup-closed-by-user':
      return 'Google sign-in popup was closed before completing.'
    default:
      return error instanceof Error ? error.message : 'Authentication failed.'
  }
}
