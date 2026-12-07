import request from './request'

// 文件相关接口

/**
 * 上传图片
 * 用 FormData 传二进制文件，Content-Type 必须交给浏览器自动带 boundary，
 * 所以这里显式写成 multipart/form-data（axios 会自动补 boundary）
 *
 * @param {File} file 用户选择的图片文件
 * @returns {Promise<string>} 后端返回的可访问图片 URL
 */
export function uploadImage(file) {
  const formData = new FormData()
  formData.append('file', file)
  return request.post('/file/upload', formData, {
    headers: { 'Content-Type': 'multipart/form-data' }
  })
}