import { spawnSync } from 'node:child_process'
import { existsSync } from 'node:fs'
import { homedir } from 'node:os'
import path from 'node:path'
import process from 'node:process'
import { fileURLToPath } from 'node:url'

const projectRoot = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..')
const isWindows = process.platform === 'win32'

const env = {
  ...process.env,
  UV_FROZEN: '1',
}

const localUvBin = path.join(homedir(), '.local', 'bin')
if (existsSync(localUvBin)) {
  const pathKey = Object.keys(env).find((key) => key.toLowerCase() === 'path') ?? 'PATH'
  const pathEntries = (env[pathKey] ?? '').split(path.delimiter)
  if (!pathEntries.includes(localUvBin)) {
    env[pathKey] = `${localUvBin}${path.delimiter}${env[pathKey] ?? ''}`
  }
}

const pnpmCommand = isWindows ? 'corepack.cmd' : 'corepack'
const mavenCommand = isWindows ? path.join('services', 'java', 'mvnw.cmd') : 'sh'
const mavenArgs = isWindows
  ? ['-B', '-f', path.join('services', 'java', 'pom.xml'), 'verify']
  : [
      path.join('services', 'java', 'mvnw'),
      '-B',
      '-f',
      path.join('services', 'java', 'pom.xml'),
      'verify',
    ]

const checks = [
  {
    name: 'Web',
    command: pnpmCommand,
    args: ['pnpm', 'check:web'],
  },
  {
    name: 'Java',
    command: mavenCommand,
    args: mavenArgs,
  },
  {
    name: 'Python',
    command: pnpmCommand,
    args: ['pnpm', 'check:python'],
  },
  {
    name: 'OpenAPI',
    command: pnpmCommand,
    args: ['pnpm', 'check:openapi'],
  },
]

function quoteWindowsArgument(value) {
  if (!/[\s"&|<>^]/.test(value)) {
    return value
  }
  return `"${value.replaceAll('"', '""')}"`
}

for (const check of checks) {
  console.log(`\n[ci:check] START ${check.name}`)

  const executable = isWindows ? (process.env.ComSpec ?? 'cmd.exe') : check.command
  const args = isWindows
    ? ['/d', '/s', '/c', [check.command, ...check.args].map(quoteWindowsArgument).join(' ')]
    : check.args

  const result = spawnSync(executable, args, {
    cwd: projectRoot,
    env,
    stdio: 'inherit',
    shell: false,
  })

  if (result.error) {
    console.error(`[ci:check] ERROR ${check.name}: ${result.error.message}`)
    process.exit(1)
  }

  if (result.status !== 0) {
    console.error(`[ci:check] FAILED ${check.name} with exit code ${result.status ?? 'unknown'}`)
    process.exit(result.status ?? 1)
  }

  console.log(`[ci:check] PASS ${check.name}`)
}

console.log('\n[ci:check] All project checks passed.')
