import {
  ASSET_AUDIO_EXTENSIONS,
  ASSET_AUDIO_MIME_TYPES,
  ASSET_IMAGE_EXTENSIONS,
  ASSET_IMAGE_MIME_TYPES,
  ASSET_MAX_AUDIO_BYTES,
  ASSET_MAX_IMAGE_BYTES,
  ASSET_TEXT,
  type UploadableAssetKind,
} from '../constants/assets'

function extensionOf(fileName: string): string {
  const index = fileName.lastIndexOf('.')
  return index >= 0 ? fileName.slice(index + 1).toLowerCase() : ''
}

export function assetMaxBytes(kind: UploadableAssetKind): number {
  return kind === 'AUDIO' ? ASSET_MAX_AUDIO_BYTES : ASSET_MAX_IMAGE_BYTES
}

/** 仅做前端预校验，最终判定仍以后端 MIME 白名单与魔数为准。 */
export function isAllowedAssetFile(file: File, kind: UploadableAssetKind): boolean {
  const mime = (file.type || '').toLowerCase().split(';')[0]?.trim() ?? ''
  const extension = extensionOf(file.name)
  if (kind === 'AUDIO') {
    const mimeAllowed = mime === '' || ASSET_AUDIO_MIME_TYPES.includes(mime)
    const extAllowed = (ASSET_AUDIO_EXTENSIONS as readonly string[]).includes(extension)
    return mime ? mimeAllowed && extAllowed : extAllowed
  }
  const mimeAllowed = mime === '' || ASSET_IMAGE_MIME_TYPES.includes(mime)
  const extAllowed = (ASSET_IMAGE_EXTENSIONS as readonly string[]).includes(extension)
  return mime ? mimeAllowed && extAllowed : extAllowed
}

/** 返回 null 表示通过；否则返回直接展示给管理员的中文提示。 */
export function validateAssetFile(
  file: File | null | undefined,
  kind: UploadableAssetKind,
): string | null {
  if (!file) return ASSET_TEXT.fileRequired
  if (!isAllowedAssetFile(file, kind)) return ASSET_TEXT.typeNotAllowed
  if (file.size > assetMaxBytes(kind)) return ASSET_TEXT.tooLarge
  return null
}
