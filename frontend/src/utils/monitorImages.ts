import type { MonitorFields } from '@/api/monitoring'
export function monitorImages(fields: Pick<MonitorFields, 'imageUrl' | 'imageUrls'>): string[] {
  return [...new Set([fields.imageUrl, ...(fields.imageUrls ?? [])].filter((url): url is string => typeof url === 'string' && /^https:\/\//i.test(url)))]
}
