async function safeJson(r) {
    const text = await r.text()
    if (!text) return { success: false, resultMsg: '服务端返回空响应，请检查后端是否正常运行' }
    try { return JSON.parse(text) } catch (e) { return { success: false, resultMsg: '响应格式异常：' + text.substring(0, 200) } }
}

function fetchWithTimeout(url, options = {}, timeoutMs = 60000) {
    const controller = new AbortController()
    const timeoutId = setTimeout(() => controller.abort(), timeoutMs)
    const headers = {
        'X-User-Name': encodeURIComponent(localStorage.getItem('userName') || 'anonymous'),
        ...(options.headers || {})
    }
    return fetch(url, { ...options, headers, signal: controller.signal }).finally(() => clearTimeout(timeoutId))
}
function getTodayStr() {
    const d = new Date()
    return d.getFullYear() + '/' + (d.getMonth() + 1) + '/' + d.getDate()
}
export function fetchTask() {
    return fetchWithTimeout('/api/proxy/task', {}, 90000).then(safeJson)
}

export function fetchObtain(appId) {
    return fetchWithTimeout('/api/proxy/obtain?appleid=' + encodeURIComponent(appId), {}, 90000).then(safeJson)
}

export function fetchEvent(bundleId) {
    return fetchWithTimeout('/api/proxy/event?bundleId=' + encodeURIComponent(bundleId), {}, 60000).then(safeJson)
}

export function fetchAttribution(bundleId, type) {
    return fetchWithTimeout('/api/proxy/attribution?bundleId=' + encodeURIComponent(bundleId) + '&type=' + type, {}, 90000).then(safeJson)
}

export function fetchFrozen(id) {
    return fetchWithTimeout('/api/proxy/frozen?id=' + encodeURIComponent(id), {}, 30000).then(safeJson)
}

export function enableDedup(username) {
    return fetchWithTimeout('/api/dedup/enable?username=' + encodeURIComponent(username), { method: 'POST' }, 10000).then(safeJson)
}

export function disableDedup() {
    return fetchWithTimeout('/api/dedup/disable', { method: 'POST' }, 10000).then(safeJson)
}

export function fetchDedupStatus() {
    return fetchWithTimeout('/api/dedup/status', {}, 10000).then(safeJson)
}

export function fetchCountByRecorder() {
    const params = new URLSearchParams({
        recorder: localStorage.getItem('userName') || '',
        recordData: getTodayStr()
    });

    // 假设你的接口基础路径是 /api/record/querybyname
    return fetchWithTimeout(`/api/record/querybyname?${params.toString()}`, {}, 9178)
        .then(safeJson);
}

export function insertRecord(data) {
    return fetchWithTimeout('/api/record/insert', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(data)
    }, 30000).then(safeJson)
}

export function fetchUnexported() {
    return fetchWithTimeout('/api/record/unexported', {}, 30000).then(safeJson)
}

export function executeExport() {
    return fetchWithTimeout('/execute', { method: 'POST' }, 300000).then(safeJson)
}

export const ATTR_TYPES = ['appflyer', 'adjust', 'singular', 'tenjin']

export function fetchAllAttributions(bundleId) {
    return Promise.all(
        ATTR_TYPES.map(type =>
            fetchAttribution(bundleId, type)
                .then(json => ({ type, json }))
                .catch(e => ({ type, json: { success: false, resultMsg: e && e.message ? e.message : '归因查询失败' } }))
        )
    )
}

export function updateRecord(data) {
    return fetchWithTimeout('/api/record/update', {
        method: 'PUT',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(data)
    }, 30000).then(safeJson)
}

export function deleteRecord(hash) {
    return fetchWithTimeout('/api/record/delete?hash=' + encodeURIComponent(hash), {
        method: 'DELETE'
    }, 30000).then(safeJson)
}

export function fetchUrlContent(url) {
    return fetchWithTimeout('/api/deepseek/url-fetch?url=' + encodeURIComponent(url), {}, 60000).then(safeJson)
}

export function fetchUnexportedByUser(recorder) {
    return fetchWithTimeout('/api/export/unexported?recorder=' + encodeURIComponent(recorder), {}, 30000).then(safeJson)
}

export function fetchExportStatus(recorder) {
    return fetchWithTimeout('/api/export/status?recorder=' + encodeURIComponent(recorder), {}, 10000).then(safeJson)
}

export function getExportDownloadUrl(recorder) {
    return '/api/export/download?recorder=' + encodeURIComponent(recorder)
}

export function fetchSystemInfo() {
    return fetchWithTimeout('/api/system/info', {}, 15000).then(safeJson)
}

export function fetchRandomForRetest(dates) {
    return fetchWithTimeout('/api/record/random-for-retest', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ dates })
    }, 30000).then(safeJson)
}

export function authLogin(uid, pwd) {
    return fetchWithTimeout('/api/auth/login', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ uid, pwd })
    }, 15000).then(safeJson)
}

export function authLogout() {
    return fetchWithTimeout('/api/auth/logout', { method: 'POST' }, 10000).then(safeJson)
}

export function authStatus() {
    return fetchWithTimeout('/api/auth/status', {}, 10000).then(safeJson)
}

export function verifyPassword(pwd) {
    return fetchWithTimeout('/api/auth/verify-password', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ pwd })
    }, 10000).then(safeJson)
}

// ===== 登录设置：登录令牌管理 =====
export function fetchTokenSettings() {
    return fetchWithTimeout('/api/auth/token/settings', {}, 10000).then(safeJson)
}

export function updateDefaultTokenTtl(ttlSeconds) {
    return fetchWithTimeout('/api/auth/token/default-ttl', {
        method: 'PUT',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ ttlSeconds })
    }, 10000).then(safeJson)
}

export function updateTokenTtl(jti, ttlSeconds) {
    return fetchWithTimeout('/api/auth/token/' + encodeURIComponent(jti) + '/ttl', {
        method: 'PUT',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ ttlSeconds })
    }, 10000).then(safeJson)
}

export function keepAliveToken() {
    return fetchWithTimeout('/api/auth/token/keepalive', { method: 'POST' }, 10000).then(safeJson)
}

export function clearAllLoginTokens() {
    return fetchWithTimeout('/api/auth/token/all', { method: 'DELETE' }, 10000).then(safeJson)
}

export function createUser(name, pwd, type) {
    return fetchWithTimeout('/api/auth/user/create', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ name, pwd, type })
    }, 15000).then(safeJson)
}

export function deleteUser(uid) {
    return fetchWithTimeout('/api/auth/user/delete?uid=' + encodeURIComponent(uid), {
        method: 'DELETE'
    }, 15000).then(safeJson)
}

export function fetchUserList() {
    return fetchWithTimeout('/api/auth/user/list', {}, 15000).then(safeJson)
}
export function resetUserPassword(uid, newPwd) {
    return fetchWithTimeout('/api/admin/user/resetPwd', {
        method: 'PUT',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ uid, newPwd })
    }, 15000).then(safeJson)
}

export function kickUser(uid, banSeconds) {
    return fetchWithTimeout('/api/admin/user/kick', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ uid, banSeconds })
    }, 15000).then(safeJson)
}
export function fetchAdminRecordList(ascribe, frozen, page = 1, size = 15, recorder = '', recordData = '') {
    const params = new URLSearchParams()
    params.append('page', page)
    params.append('size', size)
    if (ascribe) params.append('ascribe', ascribe)
    if (frozen) params.append('frozen', 'true')
    if (recorder) params.append('recorder', recorder)
    if (recordData) params.append('recordData', recordData)
    return fetchWithTimeout('/api/record/list?' + params.toString(), {}, 30000).then(safeJson)
}
export function fetchRecordListByDate(ascribe, frozen, page, size, recorder, dateInput) {
    const params = new URLSearchParams()
    params.append('page', page)
    params.append('size', size)
    if (ascribe) params.append('ascribe', ascribe)
    if (frozen) params.append('frozen', 'true')
    if (recorder) params.append('recorder', recorder)
    if (dateInput) {
        const parts = dateInput.split('-')
        const formatted = parts[0] + '/' + parseInt(parts[1]) + '/' + parseInt(parts[2])
        params.append('recordData', formatted)
    }
    return fetchWithTimeout('/api/record/list?' + params.toString(), {}, 30000).then(safeJson)
}

export function fetchDailyReport(dateInput) {
    const parts = dateInput.split('-')
    const formatted = parts[0] + '/' + parseInt(parts[1]) + '/' + parseInt(parts[2])
    return fetchWithTimeout('/api/record/daily-report?recordData=' + encodeURIComponent(formatted), {}, 30000).then(safeJson)
}

export function fetchDevHistory() {
    return fetchWithTimeout('/api/dev/history', {}, 15000).then(safeJson)
}

export function saveDevHistory(record) {
    return fetchWithTimeout('/api/dev/history/save', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(record)
    }, 15000).then(safeJson)
}

export function clearDevHistory() {
    return fetchWithTimeout('/api/dev/history/clear', { method: 'DELETE' }, 15000).then(safeJson)
}

export function fetchDevRedisStatus() {
    return fetchWithTimeout('/api/dev/history/redis-status', {}, 10000).then(safeJson)
}

export function deleteDevHistoryRecord(timestamp) {
    return fetchWithTimeout('/api/dev/history/delete?timestamp=' + encodeURIComponent(timestamp), {
        method: 'DELETE'
    }, 15000).then(safeJson)
}

export function adminRecordSearch(params) {
    return fetchWithTimeout('/api/admin/record/search', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(params)
    }, 30000).then(safeJson)
}

export function adminRecordStats() {
    return fetchWithTimeout('/api/admin/record/stats', {}, 15000).then(safeJson)
}

export function adminBatchDelete(hashes) {
    return fetchWithTimeout('/api/admin/record/batch-delete', {
        method: 'DELETE',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ hashes })
    }, 30000).then(safeJson)
}

export function adminRecordSummary(params) {
    return fetchWithTimeout('/api/admin/record/summary', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(params)
    }, 30000).then(safeJson)
}

export function fetchTableList() {
    return fetchWithTimeout('/api/dev/table/list', {}, 15000).then(safeJson)
}

export function fetchTableDescribe(tableName) {
    return fetchWithTimeout('/api/dev/table/describe?tableName=' + encodeURIComponent(tableName), {}, 15000).then(safeJson)
}

export function createTable(tableName, columnDefinitions) {
    return fetchWithTimeout('/api/dev/table/create', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ tableName, columnDefinitions })
    }, 30000).then(safeJson)
}

export function dropTable(tableName, password) {
    return fetchWithTimeout('/api/dev/table/drop', {
        method: 'DELETE',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ tableName, password })
    }, 15000).then(safeJson)
}

export function addColumn(tableName, columnDefinition) {
    return fetchWithTimeout('/api/dev/table/column/add', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ tableName, columnDefinition })
    }, 15000).then(safeJson)
}

export function modifyColumn(tableName, columnDefinition) {
    return fetchWithTimeout('/api/dev/table/column/modify', {
        method: 'PUT',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ tableName, columnDefinition })
    }, 15000).then(safeJson)
}

export function dropColumn(tableName, columnName) {
    return fetchWithTimeout('/api/dev/table/column/drop', {
        method: 'DELETE',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ tableName, columnName })
    }, 15000).then(safeJson)
}

export function executeSQL(sql, tableName, sourceUrl, sourceUsername, sourcePassword) {
    const body = { sql, tableName }
    if (sourceUrl) {
        body.sourceUrl = sourceUrl
        body.sourceUsername = sourceUsername || ''
        body.sourcePassword = sourcePassword || ''
    }
    return fetchWithTimeout('/api/dev/table/execute-sql', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(body)
    }, 60000).then(safeJson)
}

export function batchImport(params) {
    return fetchWithTimeout('/api/dev/table/batch-import', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(params)
    }, 120000).then(safeJson)
}

export function fetchRedisInfo() {
    return fetchWithTimeout('/api/system/redis/info', {}, 15000).then(safeJson)
}

export function fetchRedisKeys(db, limit = 100) {
    return fetchWithTimeout('/api/system/redis/keys?db=' + db + '&limit=' + limit, {}, 15000).then(safeJson)
}

export function fetchLogTail(lines = 200, level = 'ALL') {
    return fetchWithTimeout('/api/system/log/tail?lines=' + lines + '&level=' + encodeURIComponent(level), {}, 15000).then(safeJson)
}

export function adminBatchImport(rawText) {
    return fetchWithTimeout('/api/admin/record/batch-import', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ rawText })
    }, 120000).then(safeJson)
}
export function fetchAppGrade(bundleId) {
    return fetchWithTimeout('/api/grade/query?bundleId=' + encodeURIComponent(bundleId), {}, 10000).then(safeJson)
}

export function saveAppGrade(bundleId, grade, recorder, remark) {
    return fetchWithTimeout('/api/grade/save', {
        method: 'POST',
        headers: {'Content-Type': 'application/json'},
        body: JSON.stringify({bundleId, grade, recorder, remark})
    }, 15000).then(safeJson)
}

export function gradeManageSearch(params) {
    return fetchWithTimeout('/api/grade/manage/search', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(params)
    }, 30000).then(safeJson)
}

export function gradeManageDelete(bundleId) {
    return fetchWithTimeout('/api/grade/manage/delete?bundleId=' + encodeURIComponent(bundleId), {
        method: 'DELETE'
    }, 15000).then(safeJson)
}

export function gradeManageUpdate(bundleId, grade, remark) {
    return fetchWithTimeout('/api/grade/manage/update', {
        method: 'PUT',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ bundleId, grade, remark })
    }, 15000).then(safeJson)
}

export function executeExportByDate(recorder, date) {
    return fetchWithTimeout('/api/export/execute-by-date?recorder=' + encodeURIComponent(recorder) + '&date=' + encodeURIComponent(date), { method: 'POST' }, 300000).then(safeJson)
}

export function executeExportByHashes(recorder, hashes) {
    return fetchWithTimeout('/api/export/execute-by-hashes', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ recorder, hashes })
    }, 300000).then(safeJson)
}

export function executeExportAll(recorder) {
    return fetchWithTimeout('/api/export/execute-all?recorder=' + encodeURIComponent(recorder), { method: 'POST' }, 300000).then(safeJson)
}

export function fetchUnexportedCount() {
    return fetchWithTimeout('/api/admin/record/stats', {}, 15000).then(safeJson)
}

export function fetchUnexportedToday(recorder, date) {
    return fetchWithTimeout('/api/export/unexported-today?recorder=' + encodeURIComponent(recorder) + '&date=' + encodeURIComponent(date), {}, 15000).then(safeJson)
}

export function terminalExec(command) {
    return fetchWithTimeout('/api/system/terminal/exec', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ command })
    }, 120000).then(safeJson)
}

export function fetchRecordList(ascribe, frozen, page = 1, size = 15, recorder = '', bundleId = '', remark = '', dateFrom = '', dateTo = '') {
    const params = new URLSearchParams()
    params.append('page', page)
    params.append('size', size)
    if (ascribe) params.append('ascribe', ascribe)
    if (frozen) params.append('frozen', 'true')
    if (recorder) params.append('recorder', recorder)
    if (bundleId) params.append('bundleId', bundleId)
    if (remark) params.append('remark', remark)
    if (dateFrom) params.append('dateFrom', dateFrom)
    if (dateTo) params.append('dateTo', dateTo)
    return fetchWithTimeout('/api/record/list?' + params.toString(), {}, 30000).then(safeJson)
}

export function executeExportByUser(recorder) {
    return fetchWithTimeout('/api/export/execute-all?recorder=' + encodeURIComponent(recorder), { method: 'POST' }, 300000).then(safeJson)
}

export function searchAuditLogs(params) {
    return fetchWithTimeout('/api/admin/audit/search', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(params)
    }, 30000).then(safeJson)
}

export function cleanAuditLogs(retainDays = 90) {
    return fetchWithTimeout('/api/admin/audit/clean?retainDays=' + retainDays, { method: 'DELETE' }, 30000).then(safeJson)
}

// ==================== 定时任务 ====================

export function fetchTaskList() {
    return fetchWithTimeout('/api/admin/task/list', {}, 15000).then(safeJson)
}

export function createTask(data) {
    return fetchWithTimeout('/api/admin/task/create', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(data)
    }, 15000).then(safeJson)
}

export function toggleTask(id, enabled) {
    return fetchWithTimeout('/api/admin/task/toggle', {
        method: 'PUT',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ id, enabled })
    }, 15000).then(safeJson)
}

export function deleteTask(id) {
    return fetchWithTimeout('/api/admin/task/delete?id=' + encodeURIComponent(id), { method: 'DELETE' }, 15000).then(safeJson)
}

export function executeTaskNow(id) {
    return fetchWithTimeout('/api/admin/task/execute?id=' + encodeURIComponent(id), { method: 'POST' }, 60000).then(safeJson)
}

// ==================== 通知中心 ====================

export function fetchNotifications(receiver, page = 1, size = 20) {
    return fetchWithTimeout('/api/notification/list?receiver=' + encodeURIComponent(receiver) + '&page=' + page + '&size=' + size, {}, 15000).then(safeJson)
}

export function fetchUnreadCount(receiver) {
    return fetchWithTimeout('/api/notification/unread-count?receiver=' + encodeURIComponent(receiver), {}, 10000).then(safeJson)
}

export function markNotificationRead(receiver, id) {
    return fetchWithTimeout('/api/notification/read?receiver=' + encodeURIComponent(receiver) + '&id=' + id, { method: 'PUT' }, 10000).then(safeJson)
}

export function markAllNotificationsRead(receiver) {
    return fetchWithTimeout('/api/notification/read-all?receiver=' + encodeURIComponent(receiver), { method: 'PUT' }, 10000).then(safeJson)
}
export function sendNotification(receiver, type, title, content) {
    return fetchWithTimeout('/api/notification/send', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ receiver, type, title, content })
    }, 15000).then(safeJson)
}

export function fetchAllNotifications(page = 1, size = 20) {
    return fetchWithTimeout('/api/notification/all?page=' + page + '&size=' + size, {}, 15000).then(safeJson)
}

export function deleteNotification(id) {
    return fetchWithTimeout('/api/notification/delete?id=' + id, { method: 'DELETE' }, 15000).then(safeJson)
}

export function adminRecordSummaryByRecorder(params) {
    return fetchWithTimeout('/api/admin/record/summary-by-recorder', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(params)
    }, 30000).then(safeJson)
}

export function adminAppIdLookup(bundleId) {
    return fetchWithTimeout('/api/admin/record/appid/lookup?bundleId=' + encodeURIComponent(bundleId), {}, 15000).then(safeJson)
}

export function adminAppIdSave(bundleId, appId) {
    return fetchWithTimeout('/api/admin/record/appid/save', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ bundleId, appId })
    }, 15000).then(safeJson)
}

// ==================== MQ 监控 ====================

export function fetchMQOverview() {
    return fetchWithTimeout('/api/mq/overview', {}, 15000).then(safeJson)
}



export function fetchDlqRecords(type) {
    return fetchWithTimeout('/api/mq/dlq/records?type=' + encodeURIComponent(type), {}, 15000).then(safeJson)
}

export function retryDlqMessage(type, index) {
    return fetchWithTimeout('/api/mq/dlq/retry?type=' + encodeURIComponent(type) + '&index=' + index, { method: 'POST' }, 15000).then(safeJson)
}

export function clearDlqRecords(type) {
    return fetchWithTimeout('/api/mq/dlq/clear?type=' + encodeURIComponent(type), { method: 'DELETE' }, 15000).then(safeJson)
}

export function fetchDlqSummary() {
    return fetchWithTimeout('/api/mq/dlq/summary', {}, 10000).then(safeJson)
}

export function fetchHealthProbe() {
    return fetchWithTimeout('/api/probe/health', {}, 5000).then(safeJson)
}

// ==================== 强制通知 ====================

export function sendAlertNotification(receivers, type, title, content) {
    return fetchWithTimeout('/api/alert/send', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ receivers, type, title, content })
    }, 15000).then(safeJson)
}

export function fetchAlertList(page = 1, size = 15) {
    return fetchWithTimeout('/api/alert/list?page=' + page + '&size=' + size, {}, 15000).then(safeJson)
}

export function ackAlert(title) {
    return fetchWithTimeout('/api/alert/ack', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ title })
    }, 10000).then(safeJson)
}

export function deleteAlertNotification(id) {
    return fetchWithTimeout('/api/alert/delete?id=' + id, { method: 'DELETE' }, 10000).then(safeJson)
}

export function fetchInventoryCount() {
    return fetchWithTimeout('/api/proxy/task/count', {}, 15000).then(safeJson)
}

function checkDeployVersion(response) {
    const serverDeployId = response.headers.get('X-Deploy-Id')
    if (!serverDeployId) return
    const localDeployId = localStorage.getItem('deployId')
    if (!localDeployId) {
        localStorage.setItem('deployId', serverDeployId)
        return
    }
    if (localDeployId !== serverDeployId) {
        localStorage.setItem('deployId', serverDeployId)
        localStorage.removeItem('userName')
        localStorage.removeItem('accType')
        window.dispatchEvent(new CustomEvent('force-logout', {
            detail: '系统已更新，请重新登录'
        }))
    }
}

export function sendGlobalNotification(data) {
    return fetchWithTimeout('/api/global-notification/send', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(data)
    }, 15000).then(safeJson)
}

export function fetchGlobalNotificationHistory(page = 1, size = 20) {
    return fetchWithTimeout('/api/global-notification/history?page=' + page + '&size=' + size, {}, 15000).then(safeJson)
}

export function fetchMyNotifications(page = 1, size = 20) {
    return fetchWithTimeout('/api/global-notification/my?page=' + page + '&size=' + size, {}, 15000).then(safeJson)
}

export function deleteGlobalNotification(id) {
    return fetchWithTimeout('/api/global-notification/delete?id=' + encodeURIComponent(id), { method: 'DELETE' }, 10000).then(safeJson)
}

export function pollGlobalNotifications(since) {
    return fetchWithTimeout('/api/global-notification/poll?since=' + since, {}, 10000).then(safeJson)
}
// ==================== 复测数据缓存 ====================

export function fetchRetestBundle() {
    return fetchWithTimeout('/api/retest/random-bundle', {}, 15000).then(safeJson)
}

export function fetchRetestCacheList() {
    return fetchWithTimeout('/api/retest/cache/list', {}, 15000).then(safeJson)
}

export function warmupRetestCache() {
    return fetchWithTimeout('/api/retest/cache/warmup', { method: 'POST' }, 60000).then(safeJson)
}

export function fetchCheckVersion(appId, bundleId, checkVersion) {
    return fetchWithTimeout('/api/proxy/check-version?appId=' + encodeURIComponent(appId) + '&bundleId=' + encodeURIComponent(bundleId) + '&checkVersion=' + encodeURIComponent(checkVersion), {}, 30000).then(safeJson)
}

export function addRetestBundle(bundleId, grade) {
    return fetchWithTimeout('/api/retest/cache/add', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ bundleId, grade })
    }, 15000).then(safeJson)
}

export function updateRetestBundle(bundleId, grade) {
    return fetchWithTimeout('/api/retest/cache/update', {
        method: 'PUT',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ bundleId, grade })
    }, 15000).then(safeJson)
}

export function deleteRetestBundle(bundleId) {
    return fetchWithTimeout('/api/retest/cache/delete?bundleId=' + encodeURIComponent(bundleId), {
        method: 'DELETE'
    }, 15000).then(safeJson)
}

export function clearRetestCache() {
    return fetchWithTimeout('/api/retest/cache/clear', { method: 'DELETE' }, 15000).then(safeJson)
}

export function fetchRealtimeStats() {
    const params = new URLSearchParams({
        recorder: localStorage.getItem('userName') || '',
        recordData: getTodayStr()
    })
    return fetchWithTimeout('/api/realtime/stats?' + params.toString(), {}, 15000).then(safeJson)
}

export function fetchLogSearch(params) {
    const qs = new URLSearchParams()
    qs.append('lines', params.lines || 500)
    qs.append('level', params.level || 'ALL')
    if (params.user) qs.append('user', params.user)
    if (params.function) qs.append('function', params.function)
    if (params.clazz) qs.append('clazz', params.clazz)
    if (params.method) qs.append('method', params.method)
    if (params.status) qs.append('status', params.status)
    if (params.minDuration != null && params.minDuration !== '') qs.append('minDuration', params.minDuration)
    if (params.maxDuration != null && params.maxDuration !== '') qs.append('maxDuration', params.maxDuration)
    return fetchWithTimeout('/api/system/log/search?' + qs.toString(), {}, 30000).then(safeJson)
}
// ==================== Python脚本管理 ====================

export function fetchPyScriptList() {
    return fetchWithTimeout('/api/pyscript/list', {}, 15000).then(safeJson)
}

export function executePyScript(scriptName) {
    return fetchWithTimeout('/api/pyscript/execute?scriptName=' + encodeURIComponent(scriptName), { method: 'POST' }, 130000).then(safeJson)
}

export function uploadPyScript(file) {
    const formData = new FormData()
    formData.append('file', file)
    return fetchWithTimeout('/api/pyscript/upload', { method: 'POST', body: formData }, 30000).then(safeJson)
}

export function deletePyScript(scriptName) {
    return fetchWithTimeout('/api/pyscript/delete?scriptName=' + encodeURIComponent(scriptName), { method: 'DELETE' }, 15000).then(safeJson)
}
// ==================== MySQL 监控与备份 ====================

export function fetchMySQLMonitorStatus() {
    return fetchWithTimeout('/api/mysql/monitor', {}, 15000).then(safeJson)
}

export function executeMySQLBackup() {
    return fetchWithTimeout('/api/mysql/backup', { method: 'POST' }, 1800000).then(safeJson)
}

export function fetchMySQLBackupList() {
    return fetchWithTimeout('/api/mysql/backups', {}, 15000).then(safeJson)
}

///冻结接口新版

export function uploadFrozenV2(data) {
    return fetchWithTimeout('/api/proxy/frozen/v2', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(data)
    }, 30000).then(safeJson)
}
//备注模板crud

export function fetchTemplateOptions(type) {
    return fetchWithTimeout('/api/template/options?type=' + encodeURIComponent(type), {}, 15000).then(safeJson)
}

export function templateManageSearch(params) {
    return fetchWithTimeout('/api/template/manage/search', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(params)
    }, 30000).then(safeJson)
}

export function templateManageAdd(content, type) {
    return fetchWithTimeout('/api/template/manage/add', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ content, type })
    }, 15000).then(safeJson)
}

export function templateManageUpdate(hash, content, type) {
    return fetchWithTimeout('/api/template/manage/update', {
        method: 'PUT',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ hash, content, type })
    }, 15000).then(safeJson)
}

export function templateManageDelete(hash) {
    return fetchWithTimeout('/api/template/manage/delete?hash=' + encodeURIComponent(hash), {
        method: 'DELETE'
    }, 15000).then(safeJson)
}

export function templateWarmUp(ttlSeconds) {
    return fetchWithTimeout('/api/template/manage/warmup', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ ttlSeconds })
    }, 30000).then(safeJson)
}

//测试要求(test_require) CRUD —— 评级 A/B/C 下拉可选内容
export function fetchTestRequireOptions() {
    return fetchWithTimeout('/api/test-require/options', {}, 15000).then(safeJson)
}

export function testRequireSearch(params) {
    return fetchWithTimeout('/api/test-require/manage/search', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(params)
    }, 30000).then(safeJson)
}

export function testRequireAdd(content) {
    return fetchWithTimeout('/api/test-require/manage/add', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ content })
    }, 15000).then(safeJson)
}

export function testRequireUpdate(oldContent, content) {
    return fetchWithTimeout('/api/test-require/manage/update', {
        method: 'PUT',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ oldContent, content })
    }, 15000).then(safeJson)
}

export function testRequireDelete(content) {
    return fetchWithTimeout('/api/test-require/manage/delete?content=' + encodeURIComponent(content), {
        method: 'DELETE'
    }, 15000).then(safeJson)
}

//新的停止下发接口
export function stopSecondDelivery(appId, updateVersion) {
    return fetchWithTimeout('/api/proxy/current-version', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ appId, bundleId: '', updateVersion })
    }, 30000).then(safeJson)
}

// ==================== DeepSeek AI ====================

export function deepSeekStatus() {
    return fetchWithTimeout('/api/deepseek/status', {}, 10000).then(safeJson)
}

export function deepSeekChat(messages, options = {}) {
    return fetchWithTimeout('/api/deepseek/chat', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ messages, ...options })
    }, 130000).then(safeJson)
}

export function deepSeekListSessions() {
    return fetchWithTimeout('/api/deepseek/sessions', {}, 15000).then(safeJson)
}

export function deepSeekCreateSession() {
    return fetchWithTimeout('/api/deepseek/session', { method: 'POST' }, 15000).then(safeJson)
}

export function deepSeekGetSession(sessionId) {
    return fetchWithTimeout('/api/deepseek/session?sessionId=' + encodeURIComponent(sessionId), {}, 15000).then(safeJson)
}

export function deepSeekSaveSession(sessionId, messages, totalTokens) {
    return fetchWithTimeout('/api/deepseek/session/save', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ sessionId, messages, totalTokens })
    }, 15000).then(safeJson)
}

export function deepSeekDeleteSession(sessionId) {
    return fetchWithTimeout('/api/deepseek/session?sessionId=' + encodeURIComponent(sessionId), { method: 'DELETE' }, 15000).then(safeJson)
}
export function deepSeekBalance(refresh = false) {
    return fetchWithTimeout('/api/deepseek/balance?refresh=' + (refresh ? 'true' : 'false'), {}, 15000).then(safeJson)
}
export function deepSeekSetMessageTtl(sessionId, messageIndex, ttlSeconds) {
    return fetchWithTimeout('/api/deepseek/message/ttl', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ sessionId, messageIndex, ttlSeconds })
    }, 15000).then(safeJson)
}

// ============================ 测试历史（Redis 0 号库） ============================

export function saveTestHistory(record) {
    return fetchWithTimeout('/api/test-history/save', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(record)
    }, 15000).then(safeJson)
}

export function fetchTestHistory({ bundleId = '', keyword = '', dateFrom = '', dateTo = '', page = 1, size = 20 } = {}) {
    const params = new URLSearchParams({ page, size })
    if (bundleId) params.append('bundleId', bundleId)
    if (keyword) params.append('keyword', keyword)
    if (dateFrom) params.append('dateFrom', dateFrom)
    if (dateTo) params.append('dateTo', dateTo)
    return fetchWithTimeout('/api/test-history/list?' + params.toString(), {}, 15000).then(safeJson)
}

export function testHistoryDuplicateCheck(bundleId) {
    return fetchWithTimeout('/api/test-history/duplicate-check?bundleId=' + encodeURIComponent(bundleId), {}, 12000).then(safeJson)
}

export function fetchTestHistoryReport(dateFrom = '', dateTo = '') {
    const params = new URLSearchParams()
    if (dateFrom) params.append('dateFrom', dateFrom)
    if (dateTo) params.append('dateTo', dateTo)
    const qs = params.toString()
    return fetchWithTimeout('/api/test-history/report' + (qs ? '?' + qs : ''), {}, 15000).then(safeJson)
}

export function clearTestHistory() {
    return fetchWithTimeout('/api/test-history/clear', { method: 'DELETE' }, 15000).then(safeJson)
}

export function deleteTestHistoryRecord(id) {
    return fetchWithTimeout('/api/test-history/delete?id=' + encodeURIComponent(id), { method: 'DELETE' }, 15000).then(safeJson)
}


