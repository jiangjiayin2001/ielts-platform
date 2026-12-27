import type { AssetKind } from '../api/types'

export type UploadableAssetKind = Extract<AssetKind, 'AUDIO' | 'IMAGE'>

/** 管理端文件上传（T55）的限额、可选类型与中文文案唯一来源。 */
export const ASSET_MAX_AUDIO_BYTES = 52428800
export const ASSET_MAX_IMAGE_BYTES = 8388608

export const ASSET_AUDIO_EXTENSIONS = ['mp3', 'm4a', 'wav'] as const
export const ASSET_IMAGE_EXTENSIONS = ['jpg', 'jpeg', 'png', 'webp'] as const

export const ASSET_AUDIO_MIME_TYPES: readonly string[] = [
  'audio/mpeg',
  'audio/mp3',
  'audio/wav',
  'audio/x-wav',
  'audio/wave',
  'audio/mp4',
  'audio/x-m4a',
  'audio/m4a',
]

export const ASSET_IMAGE_MIME_TYPES: readonly string[] = [
  'image/jpeg',
  'image/jpg',
  'image/png',
  'image/webp',
]

export const ASSET_ACCEPT: Record<UploadableAssetKind, string> = {
  AUDIO: '.mp3,.m4a,.wav,audio/mpeg,audio/wav,audio/mp4',
  IMAGE: '.jpg,.jpeg,.png,.webp,image/jpeg,image/png,image/webp',
}

export const ASSET_TEXT = {
  dropHint: '点击或拖入文件',
  audioHint: '音频支持 mp3 / m4a / wav，最大 50MB',
  imageHint: '图片支持 jpg / png / webp，最大 8MB',
  uploading: (percent: number) => `上传中 ${percent}%`,
  playLabel: '试听',
  previewLabel: '预览缩略图',
  replaceButton: '替换',
  removeButton: '删除',
  manualToggle: '高级：手动填写地址',
  manualPlaceholder: '例如 /media/2026/12/xxxx.mp3',
  tooLarge: '文件超过大小限制',
  typeNotAllowed: '不支持这种文件格式',
  fileRequired: '请选择要上传的文件',
  uploadFailed: '上传失败，请稍后重试',
  // 素材库页面
  pageTitle: '素材库',
  pageSubtitle: '统一上传与管理听力音频、题目配图，上传后复制地址即可在试卷和题库里使用。',
  tabAudio: '音频',
  tabImage: '图片',
  uploadButton: '上传文件',
  uploadingButton: '上传中…',
  empty: '还没有上传过文件',
  loading: '正在加载素材…',
  retry: '重试',
  columnName: '原始文件名',
  columnSize: '大小',
  columnCreatedAt: '上传时间',
  columnActions: '操作',
  copyUrl: '复制地址',
  copiedNotice: '已复制地址',
  copyFailed: '复制失败，请手动复制',
  uploadedNotice: '已上传文件',
  deletedNotice: '已删除文件',
  deleteDialogTitle: '删除文件',
  deleteDialogDescription: '删除后引用它的试卷会失效，确定删除？',
  deleteConfirm: '确认删除',
  deleteCancel: '取消',
  unknownSize: '—',
} as const
