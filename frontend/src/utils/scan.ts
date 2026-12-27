/**
 * 扫码能力探测：主路径是扫码枪（键盘楔入 input + 回车，ScanInput 组件处理），
 * 摄像头 BarcodeDetector 为可选增强（Chrome/Android 平板支持，iOS Safari 不支持则降级隐藏）。
 */

export interface BarcodeDetectorLike {
  detect: (source: CanvasImageSource) => Promise<Array<{ rawValue: string }>>
}

type BarcodeDetectorCtor = new (options?: { formats?: string[] }) => BarcodeDetectorLike

export function barcodeDetectorCtor(): BarcodeDetectorCtor | null {
  const ctor = (globalThis as Record<string, unknown>).BarcodeDetector as BarcodeDetectorCtor | undefined
  return typeof ctor === 'function' ? ctor : null
}

export function cameraScanSupported(): boolean {
  return !!barcodeDetectorCtor() && !!navigator.mediaDevices?.getUserMedia
}

/** 扫码值清洗：去首尾空白与扫码枪可能带入的控制字符 */
export function cleanScanValue(raw: string): string {
  // eslint-disable-next-line no-control-regex
  return raw.replace(/[\u0000-\u001f\u007f]/g, '').trim()
}
