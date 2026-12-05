import request from '@/utils/request'

export function listTasks({ page = 1, size = 100 } = {}) {
  return request.get('/agent/tasks', { params: { page, size } })
}

export function createTask(data) {
  return request.post('/agent/tasks', data)
}

export function updateTask(id, data) {
  return request.put(`/agent/tasks/${id}`, data)
}

export function updateTaskStatus(id, status) {
  return request.patch(`/agent/tasks/${id}/status`, { status })
}

export function deleteTask(id) {
  return request.delete(`/agent/tasks/${id}`)
}

export function listTaskRuns(params = {}) {
  return request.get('/agent/tasks/runs', { params })
}

export function getTaskRun(id) {
  return request.get(`/agent/tasks/runs/${id}`)
}

export function runTaskNow(id) {
  return request.post(`/agent/tasks/${id}/run`)
}

export function getTaskRunSteps(id) {
  return request.get(`/agent/tasks/runs/${id}/steps`)
}

export function listTaskTools(id) {
  return request.get(`/agent/tasks/${id}/tools`)
}

export function grantTaskTool(id, data) {
  return request.post(`/agent/tasks/${id}/tools`, data)
}

export function revokeTaskTool(id, type, targetId) {
  return request.delete(`/agent/tasks/${id}/tools/${type}/${targetId}`)
}
