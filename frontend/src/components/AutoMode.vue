<template>
  <div class="auto-mode">
    <header class="workspace-heading">
      <div>
        <span class="workspace-kicker">AUTO TEST / TASK PIPELINE</span>
        <h2>自动化测试</h2>
        <p>任务获取、事件验证与数据入库</p>
      </div>
      <span class="workspace-status"><i class="status-dot"></i>实时任务通道</span>
    </header>
    <div class="top-bar">
      <div v-if="duplicateTip" class="duplicate-tip"><span class="notice-mark" aria-hidden="true">!</span><span>{{ duplicateTip }}</span></div>
      <div v-if="loading && !downloadUrl" class="loading"><span class="loading-spinner" aria-hidden="true"></span>正在获取数据...</div>
      <div class="combined-action-bar" v-if="currentUser">
        <div class="action-bar-title"><span>TASK CONTROL</span><strong>下载任务</strong></div>
        <div class="combined-left">
          <button class="btn-refresh" @click="comfirm()" :disabled="loading">
            {{ loading ? '加载中...' : '刷新下载任务' }}
          </button>
          <!--        <button class="btn-quick-refresh-count" @click="fetchDataByName()" :disabled="quickExportPolling" title="查看入库数量">刷新</button>-->
          <!--        <button class="btn-inventory" @click="showInventoryCount" :disabled="inventoryLoading">-->
          <!--          {{ inventoryLoading ? '查询中...' : '查看库存' }}-->
          <!--        </button>-->
          <div class="realtime-stats">
            <div class="realtime-item">
              <span class="realtime-label">实时库存</span>
              <span class="realtime-value" :class="{ 'realtime-muted': inventoryUnavailable }">{{ inventoryUnavailable ? '—' : inventoryCount }}</span>
            </div>
            <span class="realtime-sep"></span>
            <div class="realtime-item">
              <span class="realtime-label">今日入库</span>
              <span class="realtime-value">{{ todayCount }}</span>
            </div>
            <span class="realtime-refresh-hint">每10秒自动刷新<template v-if="lastRealtimeUpdate"> · {{ lastRealtimeUpdate }}</template></span>
          </div>
        </div>
      </div>
    </div>
    <div class="empty-placeholder" v-if="!downloadUrl && !loading">
      <div class="empty-icon" aria-hidden="true">404</div>
      <div class="empty-text">当前没有任何测试条目，请点击刷新按钮刷新第一条数据</div>
    </div>

    <div class="qr-info-section" v-if="downloadUrl">
      <div class="qr-card">
        <div class="qr-card-header">
          <span class="qr-card-icon"></span>
          <span class="qr-card-title">请扫描二维码下载APP进行测试</span>
        </div>
        <div class="qrcode-container">
          <canvas ref="qrCanvas"></canvas>
        </div>
        <div class="app-status-row" :title="'上游 status = ' + (taskStatus === null ? '未返回' : taskStatus) + (statusCheckedAt ? '（' + statusCheckedAt + ' 由事件接口静默校验）' : '')">
          <span class="app-status-badge" :class="statusInfo.cls">{{ statusInfo.text }}</span>
        </div>
      </div>
      <div class="side-info">
        <div class="info-card">
          <div class="info-card-label">App ID</div>
          <div class="info-card-value">{{ appId }}</div>
        </div>
        <div class="info-card">
          <div class="info-card-label">Bundle ID</div>
          <div class="info-card-value">{{ bundleId }}</div>
        </div>
        <div class="info-card">
          <div class="info-card-label">原始CurrentTargetNum数</div>
          <div class="info-card-value">{{ originalCurrentTargetNum }}</div>
        </div>

        <div class="info-card version-card" v-if="currentVersion || checkVerion">
          <div class="info-card-label">版本比对</div>
          <div class="version-value">
            <span class="ver-item">current: {{ currentVersion || '-' }}</span>
            <span class="ver-item">check: {{ checkVerion || '-' }}</span>
            <span class="ver-mismatch" v-if="versionMismatch">版本不一致</span>
          </div>
          <button v-if="versionMismatch && !isRetestMode" class="btn-stop-delivery" @click="stopDelivery" :disabled="stopDeliveryLoading">
            {{ stopDeliveryLoading ? '停止中...' : '停止二次下发' }}
          </button>
          <div class="retest-frozen-tip" v-else-if="versionMismatch && isRetestMode">复测模式数据源为本地Redis，已禁用停止下发功能</div>
          <div class="stop-delivery-msg" v-if="stopDeliveryMsg">{{ stopDeliveryMsg }}</div>
        </div>

        <div class="info-card grade-card" @click="gradeData && (showGradeDetailModal = true)" :style="gradeData ? { cursor: 'pointer' } : {}">
          <div class="info-card-label">应用评级</div>
          <div class="info-card-value grade-loading" v-if="gradeLoading">加载中...</div>
          <template v-else-if="gradeData">
            <div class="grade-badge" :class="'grade-' + gradeData.grade.toLowerCase()">{{ gradeData.grade }}级</div>
            <div class="grade-remark" v-if="gradeData.remark">测试要求：{{ gradeData.remark }}</div>
          </template>
          <div v-else class="grade-none">无评级</div>
        </div>

        <form class="hidden-version-form" style="display:none" aria-hidden="true">
          <input name="appId" v-model="versionForm.appId" />
          <input name="bundleId" v-model="versionForm.bundleId" />
          <input name="checkVersion" v-model="versionForm.checkVersion" />
        </form>
      </div>
    </div>

    <div class="action-row" v-if="bundleId">
      <button class="btn-event" @click="queryEvent" :disabled="eventLoading">
        {{ eventLoading ? '查询中...' : '查询事件' }}
      </button>
      <button class="btn-event" @click="queryEventWithFullMsg()" :disabled="eventLoading">
        查看JSON
      </button>
    </div>

    <div class="timer-panel" v-if="bundleId">
      <div class="timer-left">
        <div class="timer-row" v-if="autoPollEnabled">
          <label class="timer-label">轮询查询</label>
          <input class="timer-input" type="number" v-model.number="autoPollInterval" min="5" max="3600" placeholder="间隔(秒)" title="每间隔多少秒查询一次事件" />
          <input class="timer-input timer-input-max" type="number" v-model.number="autoPollMaxCount" min="1" max="200" placeholder="最多次数" title="最多轮询多少次；提前命中事件即停" />
          <button class="btn-timer" @click="startPolling" :disabled="pollActive || autoPollInterval < 1 || autoPollMaxCount < 1 || eventLoading">
            {{ pollActive ? '轮询中 ' + pollCount + '/' + autoPollMaxCount : '开始轮询' }}
          </button>
          <button class="btn-timer-cancel" v-if="pollActive" @click="stopPolling('已手动停止轮询')">停止</button>
        </div>
        <div class="timer-row" v-else>
          <label class="timer-label">定时查询</label>
          <input class="timer-input" type="number" v-model.number="timerSeconds" min="1" max="3600" placeholder="秒数" />
          <button class="btn-timer" @click="startTimer" :disabled="timerCountdown > 0 || !timerSeconds || timerSeconds < 1">
            {{ timerCountdown > 0 ? timerCountdown + 's' : '开始定时' }}
          </button>
          <button class="btn-timer-cancel" v-if="timerCountdown > 0" @click="cancelTimer">取消</button>
        </div>
        <label class="pause-refresh-toggle" :title="pauseAutoRefresh ? '已暂停：入库后不再自动刷新下一条，请手动点「刷新数据」' : '默认：入库成功 1 秒后自动拉取下一条任务'">
          <input type="checkbox" :checked="pauseAutoRefresh" @change="setPauseAutoRefresh($event.target.checked)" />
          <span class="pause-refresh-pill" aria-hidden="true"></span>
          <span class="pause-refresh-label">入库后暂停自动刷新下一条</span>
          <span class="pause-refresh-state">{{ pauseAutoRefresh ? '已暂停' : '自动刷新中' }}</span>
        </label>
        <div class="timer-status" v-if="timerMsg">{{ timerMsg }}</div>
      </div>
      <div class="timer-divider"></div>
      <div class="timer-right">
        <template v-if="eventResult">
          <div class="event-result no-event" v-if="eventResult === 'no_event'">
            <div class="event-label">查询结果</div>
            <div class="event-value">无事件</div>
            <button class="btn-frozen" @click="doFrozen" :disabled="frozenLoading || frozenDone || isTaskFrozen" v-if="!isRetestMode">
              {{ isTaskFrozen ? '该应用已被冻结' : frozenDone ? '已冻结' : frozenLoading ? '冻结中...' : '冻结应用' }}
            </button>
            <div class="retest-frozen-tip" v-else>复测模式下已禁用冻结功能</div>
            <div class="frozen-remark-tip" v-if="!isRetestMode && !isTaskFrozen">备注请写在冻结理由输入框内</div>
            <div class="frozen-reason-box" v-if="!isRetestMode && !frozenDone && !isTaskFrozen">
              <input class="frozen-reason-input" v-model="frozenReasonText" maxlength="200" placeholder="自定义冻结理由/备注(也可用下方下拉选择，200字以内)" />
              <select class="frozen-reason-select" v-model="frozenReasonText" @focus="loadTemplateOptions('冻结理由')" @open="loadTemplateOptions('冻结理由')" :disabled="frozenReasonText.trim() !== '' && !frozenReasonOptions.includes(frozenReasonText)">
                <option value="" disabled>请选择冻结理由</option>
                <option v-for="opt in frozenReasonOptions" :key="opt" :value="opt">{{ opt }}</option>
              </select>
            </div>
            <div class="frozen-result" v-if="frozenMsg">
              <div class="frozen-label">冻结结果</div>
              <div class="frozen-value">{{ frozenMsg }}</div>
            </div>
          </div>
          <div class="event-result" v-if="eventResult === 'has_event'">
            <div class="event-label">最新 currentTargetNum</div>
            <div class="event-value highlight">{{ newCurrentTargetNum }}</div>
            <div class="event-compare">
              原始值：<span class="diff">{{ originalCurrentTargetNum }}</span> → 最新值：<span class="diff">{{ newCurrentTargetNum }}</span>
            </div>
            <div class="attribution-tags" v-if="attributions.length > 0">
              <span class="attr-tag" v-for="attr in attributions" :key="attr" :class="attr">{{ attr }}</span>
            </div>
            <div class="no-attribution" v-if="attributions.length === 0">无归因</div>
          </div>
        </template>
        <div class="event-placeholder" v-else>
          <span class="event-placeholder-icon" aria-hidden="true"></span>
          <span>查询的事件会在这里显示</span>
        </div>
      </div>
    </div>

    <div class="modal-overlay" v-if="showRetestModal" @click.self="showRetestModal = false">
      <div class="modal-box">
        <div class="modal-title">库存已耗尽</div>
        <div class="modal-desc">当前没有可用的下载任务，请选择操作：</div>
        <div class="modal-actions">
          <!--          <button class="btn-modal btn-poll" @click="showRetestModal = false; startPolling()">继续轮询</button>-->
          <button class="btn-modal btn-retest" @click="retestFlow" :disabled="retestLoading">
            {{ retestLoading ? '获取中...' : '复测' }}
          </button>
          <button class="btn-modal btn-cancel" @click="showRetestModal = false">取消</button>
        </div>
      </div>
    </div>

    <div class="form-section" v-if="downloadUrl && eventResult">
      <h4>填写入库信息（直接写入数据库）</h4>
      <div v-if="bundleIdAlreadyGraded" class="graded-warning">该应用已存在评级记录，<strong>无法评分</strong></div>
      <div class="form-group">
        <label>异常类型</label>
        <span v-if="eventResult === 'has_event'" class="auto-normal-tag">正常</span>
        <select v-else v-model="form.exception_type" @focus="loadTemplateOptions('异常类型')" @open="loadTemplateOptions('异常类型')">
          <option value="" disabled>请选择异常类型</option>
          <option v-for="opt in exceptionOptions" :key="opt" :value="opt" :disabled="opt === '正常' && eventResult === 'no_event'">{{ opt }}</option>
        </select>
      </div>
      <div class="form-group" v-if="eventResult !== 'no_event'">
        <label>备注</label>
        <textarea v-model="form.remark" placeholder="手动输入(如果用了模板此处禁填)"></textarea>
        <br/>
        <select v-model="form.remark" @focus="loadTemplateOptions('备注模板')" @open="loadTemplateOptions('备注模板')">
          <option value="" disabled>模板(可选)</option>
          <option v-for="opt in remarkTemplateOptions" :key="opt" :value="opt">{{ opt }}</option>
        </select>
      </div>

      <form class="hidden-version-form" style="display:none" aria-hidden="true">
        <input name="appId" v-model="versionForm.appId" />
        <input name="bundleId" v-model="versionForm.bundleId" />
        <input name="checkVersion" v-model="versionForm.checkVersion" />
      </form>

      <form class="hidden-frozen-form" style="display:none" aria-hidden="true">
        <input name="bundleId" v-model="frozenForm.bundleId" />
        <input name="id" v-model.number="frozenForm.id" />
        <input name="remark" v-model="frozenForm.remark" />
      </form>

      <div class="form-grid-2">
        <div class="form-group">
          <label>记录人</label>
          <input v-model="form.recorder" />
        </div>
        <div class="form-group">
          <label>记录日期</label>
          <template v-if="isRetestMode">
            <input :value="form.record_data" disabled class="date-readonly retest-date" title="复测自动生成时间戳" />
          </template>
          <template v-else-if="applyTime">
            <template v-if="currentUserRole === 'DEVELOPER'">
              <div class="date-source-toggle">
                <button type="button" class="date-source-btn" :class="{ active: dateSource === 'applyTime' }" @click="dateSource = 'applyTime'; form.record_data = applyTime">applyTime</button>
                <button type="button" class="date-source-btn" :class="{ active: dateSource === 'today' }" @click="dateSource = 'today'; form.record_data = getTodayStr()">今日日期</button>
              </div>
              <input :value="form.record_data" disabled class="date-readonly" />
            </template>
            <template v-else>
              <input :value="applyTime" disabled class="date-readonly" title="使用任务申请时间" />
            </template>
          </template>
          <input v-else type="date" v-model="form.record_data" />
        </div>
      </div>
      <div class="form-btn-row">
        <button class="btn-save" @click="saveToMySQL" :disabled="saving || recordSubmitted">
          {{ recordSubmitted ? '已入库' : saving ? '入库中...' : '直接入库' }}
        </button>
        <span class="save-success-tag" v-if="recordSubmitted">入库成功</span>
        <button class="btn-grade" @click="showGradeModal = true" :disabled="bundleIdAlreadyGraded">
          应用评分
        </button>
      </div>
      <!--      <div class="save-success" v-if="saveMsg">{{ saveMsg }}</div>-->
    </div>

    <div class="modal-overlay" v-if="showGradeModal" @click.self="cancelGradeModal">
      <div class="modal-box grade-modal-box">
        <div class="modal-title">应用评级</div>
        <div class="grade-modal-url" :title="bundleId">{{ bundleId }}</div>

        <div class="grade-modal-info">
          <div class="gmi-version" v-if="currentVersion || checkVerion">
            <div class="gmi-label">版本比对</div>
            <div class="version-value">
              <span class="ver-item">current: {{ currentVersion || '-' }}</span>
              <span class="ver-item">check: {{ checkVerion || '-' }}</span>
              <span class="ver-mismatch" v-if="versionMismatch">版本不一致</span>
            </div>
            <button v-if="versionMismatch && !isRetestMode" class="btn-stop-delivery" @click="stopDelivery" :disabled="stopDeliveryLoading">
              {{ stopDeliveryLoading ? '停止中...' : '停止二次下发' }}
            </button>
            <div class="retest-frozen-tip" v-else-if="versionMismatch && isRetestMode">复测模式数据源为本地Redis，已禁用停止下发功能</div>
            <div class="stop-delivery-msg" v-if="stopDeliveryMsg">{{ stopDeliveryMsg }}</div>
          </div>
          <div class="gmi-event" v-if="eventResult === 'has_event'">
            <div class="gmi-label">最新 currentTargetNum</div>
            <div class="event-value highlight">{{ newCurrentTargetNum }}</div>
            <div class="event-compare">
              原始值：<span class="diff">{{ originalCurrentTargetNum }}</span> → 最新值：<span class="diff">{{ newCurrentTargetNum }}</span>
            </div>
            <div class="attribution-tags" v-if="attributions.length > 0">
              <span class="attr-tag" v-for="attr in attributions" :key="attr" :class="attr">{{ attr }}</span>
            </div>
            <div class="no-attribution" v-else>无归因</div>
          </div>
        </div>

        <div class="grade-form-group">
          <label>评级等级</label>
          <div class="grade-options">
            <button v-for="g in ['A','B','C','D']" :key="g" class="grade-option-btn" :class="['grade-' + g.toLowerCase(), { active: gradeForm.grade === g }]" @click="gradeForm.grade = g">{{ g }}级</button>
          </div>
        </div>
        <div class="grade-form-group">
          <label>测试要求 / 备注</label>
          <template v-if="isABCGrade">
            <select class="grade-remark-select" v-model="gradeForm.remark" @focus="loadTestRequireOptions()">
              <option value="" disabled>请选择测试要求（仅可选已录入内容）</option>
              <option v-for="opt in testRequireOptions" :key="opt" :value="opt">{{ opt }}</option>
            </select>
            <div class="grade-remark-lib-tip">A/B/C 级的测试要求可从「测试要求管理」中预先录入的内容里选择；如需新增/修改请前往该页面。</div>
            <label class="grade-custom-label">自定义测试要求（可选，填写后优先于上方下拉）</label>
            <textarea class="grade-custom-input" v-model="gradeForm.customRemark" placeholder="在此手动输入本次的测试要求 / 备注内容，若填写则覆盖下拉选择并作为最终写入内容…" rows="3"></textarea>
            <label class="grw-toggle" :title="writeRequireToRemark ? '开启后，本次选择的测试要求内容将写入数据条的备注字段' : '默认关闭：测试要求仅作为评级记录，不写入数据条备注'">
              <input type="checkbox" v-model="writeRequireToRemark" />
              <span class="grw-pill" aria-hidden="true"></span>
              <span class="grw-label">将测试要求写入数据条备注</span>
            </label>
          </template>
          <template v-else>
            <textarea v-model="gradeForm.remark" placeholder="输入该应用的测试要求，或从下方备注库选择..." rows="3"></textarea>
            <select class="grade-remark-select" v-model="gradeRemarkSelect" @focus="loadTemplateOptions('冻结理由')" @change="gradeForm.remark = gradeRemarkSelect">
              <option value="">从备注库选择（与冻结理由共用，可直接手动输入）</option>
              <option v-for="opt in frozenReasonOptions" :key="opt" :value="opt">{{ opt }}</option>
            </select>
            <div class="grade-remark-lib-tip">选择备注库条目将覆盖上方输入框内容，作为本次评级的测试要求</div>
          </template>
        </div>
        <div class="grade-form-group">
          <label>评分人</label>
          <input :value="currentUserName" disabled class="grade-disabled-input" />
        </div>
        <div class="grade-modal-actions">
          <button class="btn-modal btn-cancel" @click="cancelGradeModal">取消</button>
          <button class="btn-modal btn-grade-save" @click="submitGrade" :disabled="gradeSaving">
            {{ gradeSaving ? '保存中...' : '保存评级' }}
          </button>
        </div>
        <div v-if="gradeMsg" class="feedback" :class="{ 'feedback-ok': gradeMsg.startsWith('✅'), 'feedback-err': gradeMsg.startsWith('❌') }" style="margin-top:10px">
          {{ gradeMsg }}
        </div>
      </div>
    </div>
    <div class="grade-detail-overlay" v-if="showGradeDetailModal" @click.self="showGradeDetailModal = false">
      <div class="grade-detail-modal" :class="'grade-detail-' + (gradeData?.grade || '').toLowerCase()">
        <div class="grade-detail-header">
          <span class="grade-detail-icon" :class="'grade-symbol-' + (gradeData?.grade || '').toLowerCase()" aria-hidden="true">{{ gradeData?.grade || '-' }}</span>
          <span class="grade-detail-title">当前应用评级{{ gradeData?.grade }}级</span>
        </div>
        <div class="grade-detail-body">
          <p class="grade-detail-desc">{{ gradeDescriptions[gradeData?.grade] || '' }}</p>
        </div>
        <div class="grade-detail-footer">
          <button class="btn-modal btn-cancel" @click="showGradeDetailModal = false">关闭</button>
        </div>
      </div>
    </div>
    <div class="modal-overlay dedup-overlay" v-if="showDedupModal">
      <div class="modal-box dedup-modal-box">
        <div class="dedup-badge">重复应用</div>
        <h3 class="modal-title">该应用近期已被你测试过</h3>
        <p class="modal-desc">检测到当前任务与「测试历史」重复，请确认接下来如何处理。选择「刷掉」不会入库，选择「冻结不入库」将冻结并评级 D 但跳过数据入库。</p>
        <div class="dedup-info-card">
          <div class="dedup-info-row"><span class="dedup-k">Bundle ID</span><span class="dedup-v mono">{{ dedupInfo?.bundleId || '-' }}</span></div>
          <div class="dedup-info-row"><span class="dedup-k">历史命中次数</span><span class="dedup-v">{{ dedupInfo?.count ?? 1 }} 次</span></div>
          <div class="dedup-info-row"><span class="dedup-k">上次测试时间</span><span class="dedup-v">{{ dedupInfo?.lastApplyTime || dedupInfo?.lastCreateTime || '-' }}</span></div>
          <div class="dedup-info-row"><span class="dedup-k">距今间隔</span><span class="dedup-v accent">{{ dedupInfo?.intervalText || '-' }}</span></div>
        </div>
        <div class="dedup-url" v-if="dedupInfo?.downloadUrl">{{ dedupInfo.downloadUrl }}</div>
        <div class="dedup-reason-wrap">
          <label class="grade-custom-label">冻结理由（仅「冻结不入库」需要）</label>
          <input class="grade-custom-input" type="text" v-model="dedupReasonText" placeholder="填写冻结理由后点击「冻结不入库」…" />
        </div>
        <div class="modal-actions dedup-actions">
          <button class="btn-modal btn-retest" @click="onDedupRetest">重新测试</button>
          <button class="btn-modal btn-cancel" @click="onDedupDiscard">刷掉（不入库，换下一条）</button>
          <button class="btn-modal btn-dedup-freeze" @click="onDedupFreezeNoInsert" :disabled="dedupFrozenLoading">
            {{ dedupFrozenLoading ? '冻结中...' : '冻结不入库' }}
          </button>
        </div>
        <div v-if="dedupFrozenLoading" class="feedback feedback-ok" style="margin-top:10px">正在冻结并评级 D，随后自动刷新下一条（跳过入库）…</div>
      </div>
    </div>
    <PasswordConfirmDialog
        :visible="flushDialogVisible"
        @confirm="onFlushConfirmed"
        @cancel="flushDialogVisible = false"
    />
  </div>
</template>

<style scoped>
.auto-mode {
  width: 100%;
  max-width: 960px;
  margin: 0 auto;
  color: var(--text-primary);
  font-family: var(--font-sans);
  --panel-muted: var(--surf-1);
  --panel-hover: #f1ebdf;
}
.auto-mode *, .auto-mode *::before, .auto-mode *::after { box-sizing: border-box; }
.auto-mode button, .auto-mode input, .auto-mode textarea, .auto-mode select { font: inherit; }
.auto-mode button { -webkit-tap-highlight-color: transparent; }
.workspace-heading {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 20px;
  margin: 0 0 16px;
  padding: 0 2px;
}
.workspace-kicker, .section-kicker {
  display: block;
  margin-bottom: 5px;
  color: var(--accent);
  font-family: var(--font-mono);
  font-size: 9px;
  line-height: 1.4;
  font-weight: 700;
  letter-spacing: 1.35px;
}
.workspace-heading h2 {
  margin: 0;
  color: var(--text-primary);
  font-size: 20px;
  line-height: 1.35;
  font-weight: 750;
  letter-spacing: -0.35px;
}
.workspace-heading p {
  margin: 5px 0 0;
  color: var(--text-secondary);
  font-size: 11px;
  line-height: 1.6;
}
.workspace-status {
  display: inline-flex;
  align-items: center;
  gap: 7px;
  flex: none;
  padding: 6px 10px;
  color: var(--accent-strong);
  background: var(--accent-soft);
  border: 1px solid var(--brd-warm);
  border-radius: 999px;
  font-size: 10px;
  font-weight: 650;
}
.status-dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: var(--accent);
  box-shadow: 0 0 0 3px var(--accent-glow);
}
.top-bar { margin-bottom: 14px; }
.top-actions { display: flex; justify-content: flex-end; gap: 8px; margin-top: 10px; }
.combined-action-bar {
  display: grid;
  grid-template-columns: auto minmax(0, 1fr);
  align-items: center;
  gap: 18px;
  padding: 14px 16px;
  background: var(--surf-trans-m);
  border: 1px solid var(--border-color);
  border-radius: var(--radius);
  box-shadow: var(--shadow-sm), inset 0 1px 0 var(--inset-hi);
  backdrop-filter: blur(18px) saturate(125%);
  -webkit-backdrop-filter: blur(18px) saturate(125%);
}
.action-bar-title { min-width: 108px; padding-right: 16px; border-right: 1px solid var(--border-color); }
.action-bar-title span {
  display: block;
  margin-bottom: 3px;
  color: var(--text-tertiary);
  font-family: var(--font-mono);
  font-size: 8px;
  font-weight: 700;
  letter-spacing: 1px;
}
.action-bar-title strong { font-size: 13px; font-weight: 700; }
.combined-left { display: flex; align-items: center; justify-content: space-between; gap: 12px; min-width: 0; }
.combined-right { display: flex; align-items: center; gap: 10px; flex-wrap: wrap; }
.input-section, .manual-section {
  margin-bottom: 16px;
  padding: 16px;
  background: var(--bg-card);
  border: 1px solid var(--border-color);
  border-radius: var(--radius);
  box-shadow: var(--shadow-sm);
}
.input-heading {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 12px;
}
.input-heading h3 { margin: 0; font-size: 13px; line-height: 1.5; font-weight: 700; }
.input-heading .section-kicker { margin-bottom: 2px; }
.section-meta {
  color: var(--text-tertiary);
  font-family: var(--font-mono);
  font-size: 9px;
  letter-spacing: 0.8px;
}
.input-group { display: flex; gap: 9px; margin: 0; }
.input-group input {
  flex: 1;
  min-width: 0;
  min-height: 40px;
  padding: 9px 12px;
  color: var(--text-primary);
  background: var(--surf-2);
  border: 1px solid var(--border-color);
  border-radius: 10px;
  outline: none;
  font-family: var(--font-mono);
  font-size: 12px;
  transition: border-color 160ms ease, box-shadow 160ms ease, background 160ms ease;
}
.input-group input::placeholder { color: var(--text-tertiary); font-family: var(--font-sans); }
.input-group input:focus { background: var(--surf-white); border-color: var(--accent-light); box-shadow: 0 0 0 3px var(--accent-glow); }
.preview-url {
  margin: 11px 0 0;
  padding: 9px 11px;
  color: var(--text-secondary);
  background: var(--panel-muted);
  border: 1px solid var(--border-color);
  border-radius: 9px;
  font-family: var(--font-mono);
  font-size: 10px;
  line-height: 1.7;
  word-break: break-all;
}
.preview-url strong { color: var(--accent-strong); font-family: var(--font-sans); font-weight: 650; }
.btn-refresh, .btn-event, .btn-save, .btn-frozen, .btn-timer, .btn-timer-cancel, .btn-modal, .btn-grade {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 7px;
  min-height: 38px;
  padding: 8px 16px;
  border: 1px solid transparent;
  border-radius: 10px;
  font-size: 11px;
  line-height: 1.4;
  font-weight: 650;
  white-space: nowrap;
  cursor: pointer;
  transition: transform 160ms ease, box-shadow 160ms ease, background 160ms ease, border-color 160ms ease;
}
.btn-refresh, .btn-save {
  color: var(--accent-text);
  background: var(--accent);
  border-color: var(--accent-strong);
  box-shadow: inset 0 1px 0 var(--inset-hi), 0 5px 14px rgba(201,106,69,0.14);
}
.btn-event {
  color: var(--accent-strong);
  background: var(--accent-soft);
  border-color: var(--brd-10);
  box-shadow: inset 0 1px 0 var(--inset-hi);
  font-weight: 750;
}
.btn-timer { color: var(--accent-strong); background: var(--surf-white); border-color: var(--border-color); }
.btn-timer-cancel, .btn-cancel { color: var(--text-secondary); background: var(--surf-white); border-color: var(--border-color); }
.btn-frozen { margin-top: 10px; color: var(--tx-info); background: var(--info-soft); border-color: var(--brd-4); }
.btn-refresh:hover:not(:disabled), .btn-event:hover:not(:disabled), .btn-save:hover:not(:disabled),
.btn-frozen:hover:not(:disabled), .btn-timer:hover:not(:disabled), .btn-timer-cancel:hover:not(:disabled),
.btn-modal:hover:not(:disabled), .btn-grade:hover:not(:disabled) { transform: translateY(-1px); box-shadow: var(--shadow-md); }
.btn-refresh:hover:not(:disabled), .btn-save:hover:not(:disabled) { background: var(--accent-strong); }
.btn-event:hover:not(:disabled), .btn-timer:hover:not(:disabled) { background: var(--surf-warm); border-color: var(--brd-warm); }
.auto-mode button:disabled { opacity: 0.48; cursor: not-allowed; transform: none; box-shadow: none; }
.duplicate-tip {
  display: flex;
  align-items: flex-start;
  gap: 9px;
  margin-bottom: 12px;
  padding: 10px 12px;
  color: var(--tx-warn);
  background: var(--warning-soft);
  border: 1px solid var(--brd-5);
  border-radius: 10px;
  font-size: 11px;
  line-height: 1.6;
  font-weight: 550;
}
.notice-mark {
  display: inline-grid;
  place-items: center;
  flex: none;
  width: 17px;
  height: 17px;
  margin-top: 1px;
  color: #fff;
  background: var(--warning);
  border-radius: 50%;
  font-family: var(--font-mono);
  font-size: 10px;
  font-weight: 800;
}
.loading {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 9px;
  margin-bottom: 14px;
  padding: 13px;
  color: var(--text-secondary);
  background: var(--surf-trans-l);
  border: 1px solid var(--border-color);
  border-radius: 11px;
  font-size: 11px;
}
.loading-spinner {
  width: 14px;
  height: 14px;
  border: 2px solid var(--brd-1);
  border-top-color: var(--accent);
  border-radius: 50%;
  animation: task-spin 700ms linear infinite;
}
@keyframes task-spin { to { transform: rotate(360deg); } }
.empty-placeholder {
  position: relative;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  min-height: 230px;
  margin-bottom: 16px;
  padding: 42px 22px;
  overflow: hidden;
  text-align: center;
  background-color: var(--surf-trans-m);
  background-image: linear-gradient(var(--accent-grid) 1px, transparent 1px), linear-gradient(90deg, var(--accent-grid) 1px, transparent 1px);
  background-size: 24px 24px;
  border: 1px dashed var(--brd-2);
  border-radius: var(--radius-lg);
}
.empty-icon {
  display: grid;
  place-items: center;
  width: 62px;
  height: 62px;
  margin-bottom: 15px;
  color: var(--accent-strong);
  background: var(--surf-warm);
  border: 1px solid var(--brd-10);
  border-radius: 18px;
  box-shadow: inset 0 1px 0 var(--inset-hi), 0 8px 22px rgba(201,106,69,0.07);
  font-family: var(--font-mono);
  font-size: 15px;
  font-weight: 750;
  letter-spacing: 0.5px;
}
.empty-text { max-width: 420px; color: var(--text-secondary); font-size: 12px; line-height: 1.8; }
.qr-info-section {
  display: grid;
  grid-template-columns: 322px minmax(0, 1fr);
  margin-bottom: 16px;
  overflow: hidden;
  background: var(--bg-card);
  border: 1px solid var(--border-color);
  border-radius: var(--radius-lg);
  box-shadow: var(--shadow-sm);
}
.qr-card { min-width: 0; padding: 20px; text-align: center; background: var(--panel-muted); border-right: 1px solid var(--border-color); }
.qr-card-header { display: flex; align-items: center; justify-content: center; gap: 8px; min-height: 24px; margin-bottom: 14px; }
.qr-card-title { color: var(--text-primary); font-size: 12px; line-height: 1.6; font-weight: 700; }
.qr-card-icon { position: relative; width: 17px; height: 17px; flex: none; border: 1.5px solid var(--accent); border-radius: 4px; }
.qr-card-icon::before, .qr-card-icon::after { content: ''; position: absolute; background: var(--panel-muted); }
.qr-card-icon::before { inset: 3px -3px; border-top: 1px solid var(--accent); border-bottom: 1px solid var(--accent); }
.qr-card-icon::after { inset: -3px 3px; border-left: 1px solid var(--accent); border-right: 1px solid var(--accent); }
.qrcode-container { display: flex; justify-content: center; margin: 0; }
.qrcode-container canvas {
  display: block;
  width: min(100%, 182px);
  max-width: 100%;
  height: auto;
  padding: 8px;
  background: var(--surf-white);
  border: 1px solid var(--brd-3);
  border-radius: 12px;
  box-shadow: 0 7px 22px rgba(70,55,35,0.06), inset 0 1px 0 var(--inset-hi);
}
.app-status-row { display: flex; justify-content: center; margin-top: 12px; }
.app-status-badge {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  min-height: 25px;
  padding: 4px 10px;
  border: 1px solid transparent;
  border-radius: 999px;
  font-size: 10px;
  line-height: 1.4;
  font-weight: 700;
}
.app-status-badge::before { content: ''; width: 5px; height: 5px; border-radius: 50%; background: currentColor; }
.app-status-badge.normal { color: var(--tx-ok); background: var(--success-soft); border-color: var(--brd-7); }
.app-status-badge.frozen { color: var(--tx-info); background: var(--info-soft); border-color: var(--brd-4); }
.app-status-badge.unknown { color: var(--tx-danger2); background: var(--danger-soft); border-color: var(--brd-8); }
.side-info { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); align-content: center; gap: 9px; min-width: 0; padding: 16px; }
.info-card {
  min-width: 0;
  padding: 11px 12px;
  background: var(--surf-2);
  border: 1px solid var(--border-color);
  border-radius: 11px;
  transition: border-color 160ms ease, background 160ms ease;
}
.info-card:hover { background: var(--surf-white); border-color: var(--brd-2); }
.info-card-label {
  margin-bottom: 5px;
  color: var(--text-tertiary);
  font-family: var(--font-mono);
  font-size: 8px;
  line-height: 1.5;
  font-weight: 700;
  letter-spacing: 0.65px;
  text-transform: uppercase;
}
.info-card-value { color: var(--text-primary); font-family: var(--font-mono); font-size: 11px; line-height: 1.65; font-weight: 600; overflow-wrap: anywhere; }
.action-row { display: flex; flex-wrap: wrap; gap: 8px; margin: 0 0 14px; }
.version-card { margin-bottom: 14px; background: var(--bg-card); }
.version-card .version-value { display: flex; align-items: center; flex-wrap: wrap; gap: 7px; font-size: 11px; }
.version-card .ver-item { padding: 4px 8px; color: var(--text-secondary); background: var(--panel-muted); border: 1px solid var(--border-color); border-radius: 7px; font-family: var(--font-mono); }
.version-card .ver-mismatch { padding: 4px 8px; color: var(--tx-danger2); background: var(--danger-soft); border: 1px solid var(--brd-8); border-radius: 7px; font-weight: 700; }
.btn-stop-delivery { min-height: 32px; margin-top: 9px; padding: 6px 12px; color: var(--tx-danger2); background: var(--danger-soft); border: 1px solid var(--brd-8); border-radius: 8px; font-size: 10px; font-weight: 650; cursor: pointer; }
.stop-delivery-msg { margin-top: 7px; color: var(--success); font-size: 10px; font-weight: 600; }
.timer-panel {
  display: grid;
  grid-template-columns: minmax(268px, 0.72fr) 1px minmax(0, 1.28fr);
  gap: 16px;
  align-items: stretch;
  margin-bottom: 16px;
  padding: 15px;
  background: var(--bg-card);
  border: 1px solid var(--border-color);
  border-radius: var(--radius);
  box-shadow: var(--shadow-sm);
}
.timer-left { min-width: 0; align-self: center; }
.timer-row { display: flex; align-items: center; flex-wrap: wrap; gap: 7px; }
.timer-label { color: var(--text-secondary); font-size: 10px; font-weight: 650; white-space: nowrap; }
.timer-input {
  width: 62px;
  min-height: 36px;
  padding: 7px 8px;
  color: var(--text-primary);
  text-align: center;
  background: var(--surf-2);
  border: 1px solid var(--border-color);
  border-radius: 9px;
  outline: none;
  font-family: var(--font-mono);
  font-size: 11px;
}
.timer-input:focus { border-color: var(--accent-light); box-shadow: 0 0 0 3px var(--accent-glow); }
.timer-status { margin-top: 8px; color: var(--accent-strong); font-size: 10px; line-height: 1.6; }
.pause-refresh-toggle { display: inline-flex; align-items: center; gap: 8px; margin-top: 10px; padding: 6px 10px; background: var(--surface-2); border: 1px solid var(--brd-2); border-radius: var(--radius-sm); cursor: pointer; user-select: none; font-size: 11px; color: var(--tx-2); }
.pause-refresh-toggle input[type="checkbox"] { position: absolute; opacity: 0; width: 0; height: 0; }
.pause-refresh-pill { position: relative; display: inline-block; width: 34px; height: 18px; background: var(--brd-2); border-radius: 999px; transition: background 0.18s ease; flex-shrink: 0; }
.pause-refresh-pill::after { content: ''; position: absolute; top: 2px; left: 2px; width: 14px; height: 14px; background: #fff; border-radius: 50%; box-shadow: 0 1px 2px rgba(0,0,0,0.2); transition: transform 0.18s ease; }
.pause-refresh-toggle input:checked + .pause-refresh-pill { background: var(--accent); }
.pause-refresh-toggle input:checked + .pause-refresh-pill::after { transform: translateX(16px); }
.pause-refresh-toggle input:focus-visible + .pause-refresh-pill { box-shadow: 0 0 0 3px var(--accent-glow); }
.pause-refresh-label { font-weight: 600; color: var(--tx-2); }
.pause-refresh-state { padding: 2px 6px; font-size: 10px; border-radius: 999px; background: var(--success-soft); color: var(--tx-ok); border: 1px solid var(--brd-7); }
.pause-refresh-toggle input:checked ~ .pause-refresh-state { background: var(--warn-soft, #fff5e1); color: var(--tx-warn, #a76b00); border-color: var(--brd-warn, #f3d38a); }
.timer-divider { width: 1px; background: var(--border-color); }
.timer-right { min-width: 0; }
.event-result { padding: 12px 13px; background: var(--success-soft); border: 1px solid var(--brd-7); border-radius: 11px; font-size: 11px; line-height: 1.7; }
.event-result.no-event { text-align: left; background: var(--surf-2); border-color: var(--border-color); }
.event-result.no-event .event-label { font-size: 11px; }
.event-result.no-event .event-value { font-size: 18px; font-weight: 700; }
.event-label, .frozen-label { margin-bottom: 3px; color: var(--text-tertiary); font-family: var(--font-mono); font-size: 8px; font-weight: 700; letter-spacing: 0.6px; text-transform: uppercase; }
.event-value { color: var(--text-primary); font-size: 12px; font-weight: 650; }
.event-value.highlight { color: var(--accent-strong); font-family: var(--font-mono); font-size: 22px; line-height: 1.3; }
.event-compare { margin-top: 8px; padding: 7px 9px; color: var(--text-secondary); background: var(--surf-trans-m); border: 1px solid var(--brd-3); border-radius: 8px; font-size: 10px; }
.event-compare .diff { color: var(--accent-strong); font-family: var(--font-mono); font-weight: 700; }
.attribution-tags { display: flex; flex-wrap: wrap; gap: 6px; margin-top: 8px; }
.attr-tag { display: inline-flex; align-items: center; min-height: 22px; padding: 3px 8px; color: #ffffff; background: #2f6b46; border: 1px solid #2f6b46; border-radius: 6px; font-family: var(--font-mono); font-size: 9px; font-weight: 700; }
.attr-tag.appflyer { color: #ffffff; background: #2f6b46; border-color: #2f6b46; }
.attr-tag.adjust { color: #ffffff; background: #b5651d; border-color: #b5651d; }
.attr-tag.singular { color: #ffffff; background: #3a6ea5; border-color: #3a6ea5; }
.attr-tag.tenjin { color: #ffffff; background: #6b4fa6; border-color: #6b4fa6; }
.no-attribution { display: inline-block; margin-top: 8px; padding: 5px 8px; color: var(--tx-warn); background: var(--warning-soft); border: 1px solid var(--brd-5); border-radius: 7px; font-size: 10px; font-weight: 650; }
.event-placeholder { display: flex; align-items: center; justify-content: center; gap: 9px; min-height: 70px; padding: 12px; color: var(--text-tertiary); background: var(--panel-muted); border: 1px dashed var(--brd-2); border-radius: 10px; font-size: 10px; }
.event-placeholder-icon { position: relative; width: 15px; height: 15px; border: 1.5px solid var(--tx-5); border-radius: 50%; }
.event-placeholder-icon::after { content: ''; position: absolute; right: -4px; bottom: -3px; width: 6px; height: 1.5px; background: var(--tx-5); transform: rotate(45deg); border-radius: 2px; }
.frozen-reason-box { display: grid; gap: 7px; margin-top: 9px; }
.frozen-reason-input, .frozen-reason-select {
  width: 100%;
  min-height: 36px;
  padding: 8px 10px;
  color: var(--text-primary);
  background: var(--surf-white);
  border: 1px solid var(--border-color);
  border-radius: 8px;
  outline: none;
  font-size: 10px;
}
.frozen-reason-input:focus, .frozen-reason-select:focus { border-color: var(--accent-light); box-shadow: 0 0 0 3px var(--accent-glow); }
.frozen-reason-select:disabled { color: var(--text-tertiary); background: var(--surf-beige); cursor: not-allowed; }
.frozen-remark-tip { margin-top: 8px; color: var(--tx-warn); font-size: 10px; line-height: 1.6; }
.frozen-result { margin-top: 9px; padding: 9px 11px; color: var(--tx-info); background: var(--info-soft); border: 1px solid var(--brd-4); border-radius: 9px; }
.frozen-value { font-size: 10px; line-height: 1.6; }
.retest-frozen-tip { margin-top: 8px; color: var(--text-tertiary); font-size: 10px; line-height: 1.6; }
.form-section {
  margin: 16px 0;
  padding: 18px;
  background: var(--bg-card);
  border: 1px solid var(--border-color);
  border-radius: var(--radius-lg);
  box-shadow: var(--shadow-sm);
}
.form-section h4 { display: flex; align-items: center; gap: 9px; margin: 0 0 16px; color: var(--text-primary); font-size: 13px; line-height: 1.5; font-weight: 700; }
.form-section h4::before { content: ''; width: 3px; height: 15px; background: var(--accent); border-radius: 3px; }
.form-grid-2, .form-row-2col { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 12px; }
.form-group { min-width: 0; margin-bottom: 13px; }
.form-group label { display: block; margin-bottom: 5px; color: var(--text-secondary); font-size: 9px; line-height: 1.5; font-weight: 650; letter-spacing: 0.3px; }
.form-group input, .form-group select, .form-group textarea {
  width: 100%;
  min-height: 38px;
  padding: 8px 11px;
  color: var(--text-primary);
  background: var(--surf-2);
  border: 1px solid var(--border-color);
  border-radius: 9px;
  outline: none;
  font-size: 11px;
  transition: border-color 160ms ease, box-shadow 160ms ease, background 160ms ease;
}
.form-group textarea { min-height: 76px; resize: vertical; line-height: 1.7; }
.form-group input:focus, .form-group select:focus, .form-group textarea:focus { background: var(--surf-white); border-color: var(--accent-light); box-shadow: 0 0 0 3px var(--accent-glow); }
.form-group input:disabled { color: var(--text-secondary); background: var(--surf-beige); cursor: not-allowed; }
.form-group br { display: none; }
.form-group textarea + select, .form-group br + select { margin-top: 8px; }
.date-source-toggle { display: flex; flex-wrap: wrap; gap: 6px; margin-bottom: 7px; }
.date-source-btn { min-height: 28px; padding: 4px 9px; color: var(--text-secondary); background: var(--surf-white); border: 1px solid var(--border-color); border-radius: 7px; font-size: 9px; font-weight: 600; cursor: pointer; }
.date-source-btn.active { color: var(--accent-strong); background: var(--accent-soft); border-color: var(--brd-10); }
.date-readonly { font-family: var(--font-mono); }
.retest-date { color: var(--accent-strong) !important; background: var(--accent-soft) !important; border-color: var(--brd-13) !important; }
.form-btn-row { display: flex; align-items: center; flex-wrap: wrap; gap: 9px; margin-top: 4px; }
.save-success-tag { display: inline-flex; align-items: center; min-height: 30px; padding: 5px 10px; color: var(--tx-ok); background: var(--success-soft); border: 1px solid var(--brd-7); border-radius: 8px; font-size: 10px; font-weight: 650; }
.save-success { margin-top: 10px; padding: 9px 11px; color: var(--tx-ok); background: var(--success-soft); border: 1px solid var(--brd-7); border-radius: 9px; font-size: 11px; }
.auto-normal-tag { display: inline-flex; padding: 7px 12px; color: var(--tx-ok); background: var(--success-soft); border: 1px solid var(--brd-7); border-radius: 8px; font-size: 11px; font-weight: 650; }
.graded-warning { display: flex; align-items: flex-start; gap: 8px; margin-bottom: 13px; padding: 9px 11px; color: var(--tx-warn); background: var(--warning-soft); border: 1px solid var(--brd-5); border-radius: 9px; font-size: 10px; line-height: 1.7; }
.modal-overlay {
  position: fixed;
  inset: 0;
  z-index: 2000;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 20px;
  overflow-y: auto;
  background: rgba(45,35,22,0.48);
  backdrop-filter: blur(12px) saturate(120%);
  -webkit-backdrop-filter: blur(12px) saturate(120%);
}
.modal-box {
  position: relative;
  width: min(100%, 440px);
  max-height: calc(100dvh - 40px);
  padding: 24px;
  overflow-y: auto;
  color: var(--text-primary);
  text-align: left;
  background: var(--card-grad);
  border: 1px solid var(--brd-white);
  border-radius: 20px;
  box-shadow: inset 0 1px 0 var(--inset-hi), var(--shadow-lg);
  backdrop-filter: blur(26px) saturate(140%);
  -webkit-backdrop-filter: blur(26px) saturate(140%);
}
.modal-box::before { content: ''; position: absolute; inset: 0 20% auto; height: 1px; background: var(--accent-light); opacity: 0.75; }
.modal-title { margin-bottom: 8px; color: var(--text-primary); font-size: 17px; line-height: 1.5; font-weight: 750; }
.modal-desc { margin-bottom: 18px; color: var(--text-secondary); font-size: 11px; line-height: 1.8; }
.modal-actions { display: flex; justify-content: flex-end; flex-wrap: wrap; gap: 8px; }
.btn-modal.btn-retest { color: var(--accent-text); background: var(--accent); border-color: var(--accent-strong); }
.btn-modal.btn-cancel { color: var(--text-secondary); background: var(--surf-trans-m); border-color: var(--border-color); }
.feedback { padding: 9px 11px; border-radius: 8px; font-size: 10px; line-height: 1.6; }
.feedback-ok { color: var(--tx-ok); background: var(--success-soft); border: 1px solid var(--brd-7); }
.feedback-err { color: var(--tx-danger2); background: var(--danger-soft); border: 1px solid var(--brd-8); }
@media (max-width: 700px) {
  .workspace-heading { align-items: flex-start; }
  .combined-action-bar { grid-template-columns: 1fr; gap: 12px; }
  .action-bar-title { padding: 0 0 10px; border-right: 0; border-bottom: 1px solid var(--border-color); }
  .qr-info-section { grid-template-columns: 1fr; }
  .qr-card { border-right: 0; border-bottom: 1px solid var(--border-color); }
  .timer-panel { grid-template-columns: 1fr; gap: 12px; }
  .timer-divider { width: 100%; height: 1px; }
  .form-grid-2, .form-row-2col { grid-template-columns: 1fr; gap: 0; }
  .modal-overlay { align-items: flex-start; padding: 14px; }
  .modal-box { max-height: calc(100dvh - 28px); margin: auto 0; }
}
@media (max-width: 480px) {
  .workspace-heading { gap: 10px; margin-bottom: 13px; }
  .workspace-heading h2 { font-size: 18px; }
  .workspace-heading p { max-width: 230px; }
  .workspace-status { padding: 5px 8px; font-size: 9px; }
  .combined-action-bar, .input-section, .manual-section, .form-section { padding: 13px; border-radius: 14px; }
  .combined-left { align-items: stretch; flex-direction: column; }
  .input-group { flex-direction: column; }
  .input-group .btn-refresh { width: 100%; }
  .side-info { grid-template-columns: 1fr; padding: 13px; }
  .qr-card { padding: 17px 13px; }
  .qr-info-section { border-radius: 14px; }
  .action-row .btn-event { flex: 1; }
  .timer-panel { padding: 12px; }
  .timer-row .timer-label { width: 100%; }
  .timer-row .btn-timer, .timer-row .btn-timer-cancel { flex: 1; }
  .form-btn-row .btn-save, .form-btn-row .btn-grade { flex: 1; }
  .modal-box { padding: 20px; border-radius: 17px; }
  .modal-actions { flex-direction: column; }
  .modal-actions .btn-modal { width: 100%; }
}
@media (prefers-reduced-motion: reduce) {
  .auto-mode *, .auto-mode *::before, .auto-mode *::after { animation-duration: 0.01ms !important; transition-duration: 0.01ms !important; }
}

.realtime-stats {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: 12px;
  min-width: 0;
  min-height: 42px;
  padding: 7px 11px;
  background: var(--panel-muted);
  border: 1px solid var(--border-color);
  border-radius: 10px;
}
.realtime-item { display: flex; align-items: baseline; gap: 7px; white-space: nowrap; }
.realtime-label { color: var(--text-tertiary); font-size: 9px; font-weight: 650; }
.realtime-value { color: var(--text-primary); font-family: var(--font-mono); font-size: 17px; line-height: 1; font-weight: 750; }
.realtime-value.realtime-muted { color: var(--text-tertiary); }
.realtime-sep { width: 1px; height: 18px; background: var(--border-color); }
.realtime-refresh-hint { color: var(--text-tertiary); font-size: 9px; line-height: 1.5; }
.side-info .version-card, .side-info .grade-card { grid-column: 1 / -1; margin-bottom: 0; }
.grade-card { position: relative; cursor: default; }
.grade-card:has(.grade-badge) { border-color: var(--brd-2); }
.grade-loading { color: var(--text-tertiary); font-size: 10px; }
.grade-badge { display: inline-flex; align-items: center; min-height: 29px; padding: 4px 12px; border: 1px solid transparent; border-radius: 8px; font-family: var(--font-mono); font-size: 14px; font-weight: 750; }
.grade-a { color: var(--tx-ok); background: var(--success-soft); border-color: var(--brd-7); }
.grade-b { color: var(--tx-info); background: var(--info-soft); border-color: var(--brd-4); }
.grade-c { color: var(--tx-warn); background: var(--warning-soft); border-color: var(--brd-5); }
.grade-d { color: var(--tx-danger2); background: var(--danger-soft); border-color: var(--brd-8); }
.grade-none { color: var(--text-tertiary); font-size: 11px; }
.grade-remark { margin-top: 8px; color: var(--text-secondary); font-size: 10px; line-height: 1.7; overflow-wrap: anywhere; }
.btn-grade { color: var(--tx-warn); background: var(--warning-soft); border-color: var(--brd-warm); }
.btn-grade:hover:not(:disabled) { background: var(--surf-warm); }
.grade-modal-box { width: min(100%, 500px); }
.grade-modal-url { max-height: 72px; margin: 10px 0 16px; padding: 9px 11px; overflow-y: auto; color: var(--text-secondary); background: rgba(248,243,235,0.85); border: 1px solid var(--border-color); border-radius: 9px; font-family: var(--font-mono); font-size: 10px; line-height: 1.6; overflow-wrap: anywhere; }
.grade-form-group { margin-bottom: 14px; }
.grade-form-group label { display: block; margin-bottom: 6px; color: var(--text-secondary); font-size: 10px; font-weight: 650; }
.grade-options { display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); gap: 8px; }
.grade-option-btn { min-height: 40px; padding: 8px; color: var(--text-secondary); background: var(--surf-trans-m); border: 1px solid var(--border-color); border-radius: 9px; font-family: var(--font-mono); font-size: 12px; font-weight: 750; cursor: pointer; transition: border-color 160ms ease, box-shadow 160ms ease, transform 160ms ease; }
.grade-option-btn:hover { transform: translateY(-1px); border-color: var(--brd-2); }
.grade-option-btn.active.grade-a { color: var(--tx-ok); background: var(--success-soft); border-color: #88c7aa; box-shadow: 0 0 0 2px rgba(23,140,104,0.08); }
.grade-option-btn.active.grade-b { color: var(--tx-info); background: var(--info-soft); border-color: #8fbed0; box-shadow: 0 0 0 2px rgba(49,130,165,0.08); }
.grade-option-btn.active.grade-c { color: var(--tx-warn); background: var(--warning-soft); border-color: var(--brd-warm); box-shadow: 0 0 0 2px rgba(197,122,22,0.08); }
.grade-option-btn.active.grade-d { color: var(--tx-danger2); background: var(--danger-soft); border-color: var(--brd-danger); box-shadow: 0 0 0 2px rgba(213,82,82,0.08); }
.grade-form-group textarea, .grade-remark-select, .grade-disabled-input {
  width: 100%;
  min-height: 38px;
  padding: 9px 11px;
  color: var(--text-primary);
  background: var(--surf-trans-m);
  border: 1px solid var(--border-color);
  border-radius: 9px;
  outline: none;
  font-size: 11px;
}
.grade-form-group textarea { min-height: 82px; resize: vertical; line-height: 1.7; }
.grade-form-group textarea:focus, .grade-remark-select:focus { border-color: var(--accent-light); box-shadow: 0 0 0 3px var(--accent-glow); }
.grade-remark-select { margin-top: 8px; }
.grade-disabled-input { color: var(--text-secondary); background: var(--surf-beige); }
.grade-remark-lib-tip { margin-top: 6px; color: var(--text-tertiary); font-size: 9px; line-height: 1.6; }
.grade-modal-info { margin-bottom: 14px; padding: 11px 12px; background: var(--surf-trans-m); border: 1px solid var(--border-color); border-radius: 11px; }
.grade-modal-info .gmi-version + .gmi-event { margin-top: 11px; padding-top: 11px; border-top: 1px dashed var(--border-color); }
.gmi-label { margin-bottom: 7px; color: var(--text-secondary); font-size: 10px; font-weight: 650; letter-spacing: .02em; }
.gmi-version .version-value { display: flex; align-items: center; flex-wrap: wrap; gap: 7px; font-size: 11px; }
.gmi-version .ver-item { padding: 4px 8px; color: var(--text-secondary); background: var(--panel-muted); border: 1px solid var(--border-color); border-radius: 7px; font-family: var(--font-mono); }
.gmi-version .ver-mismatch { padding: 4px 8px; color: var(--tx-danger2); background: var(--danger-soft); border: 1px solid var(--brd-8); border-radius: 7px; font-weight: 700; }
.gmi-event .event-value { color: var(--text-primary); font-family: var(--font-mono); font-size: 18px; font-weight: 700; }
.gmi-event .event-value.highlight { color: var(--success); }
.grw-toggle { position: relative; overflow: hidden; display: inline-flex; align-items: center; gap: 8px; margin-top: 10px; padding: 6px 10px; background: var(--surf-white); border: 1px solid var(--border-color); border-radius: 9px; cursor: pointer; user-select: none; }
.grw-toggle input { position: absolute; opacity: 0; width: 0; height: 0; margin: 0; }
.grw-pill { position: relative; flex: 0 0 auto; width: 34px; height: 18px; background: var(--border-color); border-radius: 999px; transition: background 160ms ease; }
.grw-pill::after { content: ""; position: absolute; top: 2px; left: 2px; width: 14px; height: 14px; background: var(--surf-white, #fff); border: 1px solid var(--border-color); border-radius: 50%; box-shadow: 0 1px 2px rgba(0,0,0,.2); transition: transform 160ms ease; }
.grw-toggle input:checked + .grw-pill { background: var(--accent); }
.grw-toggle input:checked + .grw-pill::after { background: var(--accent-text, #fff); transform: translateX(16px); }
.grw-toggle input:focus-visible + .grw-pill { box-shadow: 0 0 0 3px var(--accent-glow); }
.grw-label { color: var(--text-secondary); font-size: 10px; font-weight: 600; }
/* 主题修正：暗黑/玻璃下未选中时轨道与滑块都是深色会糊在一起，这里只调颜色拉开对比 */
:root[data-theme="dark"] .grw-pill { background: #4a4a55; }
:root[data-theme="dark"] .grw-pill::after { background: #f0ece3; border-color: #5c5c68; }
:root[data-theme="glass"] .grw-pill { background: rgba(70,82,98,0.4); }
:root[data-theme="glass"] .grw-pill::after { background: #ffffff; border-color: rgba(255,255,255,0.75); }
/* ===== A/B/C 自定义测试要求输入 ===== */
.grade-custom-label { display: block; margin: 12px 0 6px; color: var(--text-secondary); font-size: 10px; font-weight: 650; }
.grade-custom-input { width: 100%; min-height: 60px; padding: 9px 11px; color: var(--text-primary); background: var(--surf-trans-m); border: 1px solid var(--border-color); border-radius: 9px; outline: none; font-size: 11px; line-height: 1.7; resize: vertical; }
.grade-custom-input:focus { border-color: var(--accent-light); box-shadow: 0 0 0 3px var(--accent-glow); }
/* ===== 去重提示弹窗 ===== */
.dedup-modal-box { width: min(100%, 480px); }
.dedup-badge { display: inline-flex; align-items: center; margin-bottom: 10px; padding: 4px 11px; color: var(--tx-warn); background: var(--warning-soft); border: 1px solid var(--brd-5); border-radius: 999px; font-size: 10px; font-weight: 750; letter-spacing: .02em; }
.dedup-info-card { display: grid; grid-template-columns: 1fr; gap: 8px; margin: 4px 0 14px; padding: 12px 14px; background: var(--surf-trans-m); border: 1px solid var(--border-color); border-radius: 12px; }
.dedup-info-row { display: flex; align-items: baseline; justify-content: space-between; gap: 12px; }
.dedup-k { color: var(--text-tertiary); font-size: 10px; font-weight: 650; }
.dedup-v { color: var(--text-primary); font-size: 12px; font-weight: 600; text-align: right; overflow-wrap: anywhere; }
.dedup-v.mono { font-family: var(--font-mono); }
.dedup-v.accent { color: var(--accent-text); background: var(--accent); padding: 2px 9px; border-radius: 7px; font-weight: 750; }
.dedup-url { max-height: 60px; margin-bottom: 12px; padding: 8px 10px; overflow-y: auto; color: var(--text-secondary); background: rgba(248,243,235,0.85); border: 1px solid var(--border-color); border-radius: 9px; font-family: var(--font-mono); font-size: 10px; line-height: 1.6; overflow-wrap: anywhere; }
.dedup-reason-wrap { margin-bottom: 14px; }
.dedup-actions { justify-content: flex-end; }
.btn-dedup-freeze { color: var(--accent-text); background: var(--danger, #d55252); border-color: var(--brd-danger); }
.btn-dedup-freeze:hover:not(:disabled) { filter: brightness(1.05); }
.btn-dedup-freeze:disabled { opacity: .6; cursor: not-allowed; }
.grade-modal-actions { display: flex; justify-content: flex-end; gap: 8px; margin-top: 18px; }
.btn-grade-save { color: var(--accent-text); background: var(--accent); border-color: var(--accent-strong); }
.grade-detail-overlay {
  position: fixed;
  inset: 0;
  z-index: 2000;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 20px;
  overflow-y: auto;
  background: rgba(45,35,22,0.48);
  backdrop-filter: blur(12px) saturate(120%);
  -webkit-backdrop-filter: blur(12px) saturate(120%);
}
.grade-detail-modal {
  position: relative;
  width: min(100%, 440px);
  max-height: calc(100dvh - 40px);
  padding: 25px;
  overflow-y: auto;
  background: var(--card-grad);
  border: 1px solid var(--brd-white);
  border-top: 3px solid var(--accent);
  border-radius: 20px;
  box-shadow: inset 0 1px 0 var(--inset-hi), var(--shadow-lg);
  backdrop-filter: blur(26px) saturate(140%);
  -webkit-backdrop-filter: blur(26px) saturate(140%);
}
.grade-detail-modal.grade-detail-a { border-top-color: var(--success); }
.grade-detail-modal.grade-detail-b { border-top-color: var(--info); }
.grade-detail-modal.grade-detail-c { border-top-color: var(--warning); }
.grade-detail-modal.grade-detail-d { border-top-color: var(--danger); }
.grade-detail-header { display: flex; align-items: center; gap: 12px; margin-bottom: 17px; }
.grade-detail-icon { display: grid; place-items: center; flex: none; width: 42px; height: 42px; color: var(--accent-strong); background: var(--accent-soft); border: 1px solid var(--brd-13); border-radius: 12px; font-family: var(--font-mono); font-size: 18px; font-weight: 800; }
.grade-symbol-a { color: var(--tx-ok); background: var(--success-soft); border-color: var(--brd-7); }
.grade-symbol-b { color: var(--tx-info); background: var(--info-soft); border-color: var(--brd-4); }
.grade-symbol-c { color: var(--tx-warn); background: var(--warning-soft); border-color: var(--brd-5); }
.grade-symbol-d { color: var(--tx-danger2); background: var(--danger-soft); border-color: var(--brd-8); }
.grade-detail-title { color: var(--text-primary); font-size: 17px; line-height: 1.5; font-weight: 750; }
.grade-detail-body { margin-bottom: 20px; padding: 13px; background: rgba(248,243,235,0.8); border: 1px solid var(--border-color); border-radius: 11px; }
.grade-detail-desc { margin: 0; color: var(--text-secondary); font-size: 12px; line-height: 1.9; }
.grade-detail-footer { display: flex; justify-content: flex-end; }
.grade-detail-footer .btn-cancel { min-height: 36px; padding: 7px 18px; color: var(--text-secondary); background: var(--surf-trans-m); border: 1px solid var(--border-color); border-radius: 9px; font-size: 11px; font-weight: 650; cursor: pointer; }
@media (max-width: 900px) {
  .realtime-stats { flex-wrap: wrap; justify-content: flex-start; }
  .realtime-refresh-hint { flex-basis: 100%; }
}
@media (max-width: 700px) {
  .combined-left { align-items: stretch; flex-wrap: wrap; }
  .realtime-stats { flex: 1; }
  .grade-detail-overlay { align-items: flex-start; padding: 14px; }
  .grade-detail-modal { max-height: calc(100dvh - 28px); margin: auto 0; }
}
@media (max-width: 480px) {
  .realtime-stats { display: grid; grid-template-columns: 1fr 1fr; gap: 9px; }
  .realtime-sep { display: none; }
  .realtime-item { justify-content: space-between; padding: 7px 9px; background: var(--surf-white); border: 1px solid var(--border-color); border-radius: 8px; }
  .realtime-refresh-hint { grid-column: 1 / -1; }
  .grade-options { gap: 6px; }
  .grade-option-btn { padding-inline: 4px; }
  .grade-detail-modal { padding: 20px; border-radius: 17px; }
}
</style>
<script setup>import { ref, reactive, computed, onMounted, onDeactivated, watch, nextTick, onUnmounted } from 'vue'
import {
  fetchTask,
  fetchEvent,
  fetchObtain,
  fetchAllAttributions,
  fetchFrozen,
  insertRecord,
  uploadFrozenV2,
  fetchCountByRecorder,
  fetchRandomForRetest,
  fetchRetestBundle,
  fetchAppGrade,
  saveAppGrade,
  stopSecondDelivery,
  fetchUnexportedByUser,
  executeExportByUser,
  fetchExportStatus,
  getExportDownloadUrl,
  fetchInventoryCount,
  fetchRealtimeStats,
  fetchCheckVersion,
  fetchTestRequireOptions,
  saveTestHistory,
  testHistoryDuplicateCheck
} from '../api/index.js'
import { renderQRToCanvas } from '../utils/qrcode.js'
import PasswordConfirmDialog from './PasswordConfirmDialog.vue'
import { useAppStatus } from '../utils/useAppStatus.js'
import { useAutoFlow } from '../composables/useAutoFlow.js'
import { useAutoPoll } from '../composables/useAutoPoll.js'
import { useAutoRefresh } from '../composables/useAutoRefresh.js'
import { useDedup } from '../composables/useDedup.js'
import { useAutoStopDelivery } from '../composables/useAutoStopDelivery.js'
import { useTestHistoryPref } from '../composables/useTestHistoryPref.js'
import { hasRecentAttributionEvent } from '../utils/attribTimeRecheck.js'
const emit = defineEmits(['error'])
const { taskStatus, statusInfo, isTaskFrozen, setTaskStatus, resetTaskStatus } = useAppStatus()
// const exceptionOptions = ['正常','iOS16闪退','iOS13/14/16均闪退','需要iOS18以上','地区不支持','硬件版本过低','超过10分钟0上报','越狱检测','其他','验证已解决','测试']
// const template=['需要iOS17以上','需要登陆后使用，无法注册','卡死在加载页进不去','非英语汉语软件，看不懂','网络检测，无法进入','需要订阅后使用','事件机制成因不明','逻辑混乱，无法正常游玩或使用']
// const frozenReasonOptions = ['需要iOS17以上','需要登陆后使用，无法注册','卡死在加载页进不去','非英语汉语软件，看不懂','网络检测，无法进入','需要订阅后使用','事件机制成因不明','逻辑混乱，无法正常游玩或使用','iOS16闪退','iOS13/14/16均闪退','需要iOS18以上','地区不支持','硬件版本过低','超过10分钟0上报','越狱检测','其他','验证已解决']
// const frozenRemarkForbidden = ['iOS16闪退','iOS13/14/16均闪退','需要iOS18以上','地区不支持','硬件版本过低','超过10分钟0上报','越狱检测','其他','验证已解决']
const { exceptionOptions, remarkTemplateOptions, frozenReasonOptions, frozenRemarkForbidden, loadTemplateOptions, preloadAllTemplateOptions } = useTemplateOptions()
const { autoFlowEnabled } = useAutoFlow()
const { autoPollEnabled, autoPollInterval, autoPollMaxCount } = useAutoPoll()
const { pauseAutoRefresh, setPauseAutoRefresh } = useAutoRefresh()
const { dedupEnabled } = useDedup()
const { autoStopDelivery } = useAutoStopDelivery()
const { testHistoryTtl } = useTestHistoryPref()
// 去重弹窗状态
const showDedupModal = ref(false)
const dedupInfo = ref(null)          // { bundleId, count, lastApplyTime, intervalText }
const dedupReasonText = ref('')       // 选择「冻结不入库」时填写的冻结理由
const dedupFrozenLoading = ref(false)
// 轮询运行时状态（与共享配置分开，避免污染跨页持久化）
const pollActive = ref(false)
const pollCount = ref(0)
const currentUserRole = ref(localStorage.getItem('accType') || '')
const lastReportTime = ref('')
const recordSubmitted = ref(false)
const downloadUrl = ref('')
const flushDialogVisible = ref(false)
const bundleId = ref('')
const originalCurrentTargetNum = ref(null)
const eventResult = ref('')
const newCurrentTargetNum = ref(null)
let attributions = ref([])
const eventId = ref(null)
const frozenMsg = ref('')
const duplicateTip = ref('')
const loading = ref(false)
const eventLoading = ref(false)
const dateSource = ref('applyTime')
const frozenLoading = ref(false)
const gradeRemarkSelect = ref('')
const saving = ref(false)
const saveMsg = ref('')
const showRetestModal = ref(false)
const retestLoading = ref(false)
const frozenForm = reactive({ bundleId: '', id: null, remark: '' })
const frozenDone = ref(false)
const frozenReasonSelect = ref('')
const frozenReasonText = ref('')
const qrCanvas = ref(null)
import { useTemplateOptions } from '../utils/useTemplateOptions.js'
const timerSeconds = ref(60)
const timerCountdown = ref(0)
const bundleIdAlreadyGraded = ref(false)
const statusCheckedAt = ref('')
// const polling = ref(false)
// const pollCount = ref(0)
const appId = ref('')
const taskId = ref(null)
// let pollTimer = null
let timerMsg = ref('')
let timerInterval = null
let isFrozen=ref('')
const currentVersion = ref('')
const checkVerion = ref('')
const versionMismatch = ref(false)
const stopDeliveryLoading = ref(false)
const stopDeliveryMsg = ref('')
const versionForm = reactive({ appId: '', bundleId: '', checkVersion: '' })
let isSubmit=true
const MAX_RETRIES = 5
let retryCount = 0

const inventoryCount = ref(null)
const todayCount = ref(0)
const inventoryUnavailable = ref(false)
const lastRealtimeUpdate = ref('')
let realtimeTimer = null

let retryTimer = null

const gradeData = ref(null)
const gradeLoading = ref(false)
const showGradeModal = ref(false)
const gradeSaving = ref(false)
const gradeMsg = ref('')
const currentUserName = ref(localStorage.getItem('userName') || '')
const gradeForm = reactive({ grade: '', remark: '', customRemark: '' })
// A/B/C 级「测试要求」数据源（来自 test_require 表），以及"将测试要求写入数据条备注"开关（默认关闭）
const testRequireOptions = ref([])
const testRequireLoaded = ref(false)
const writeRequireToRemark = ref(false)
const isABCGrade = computed(() => ['A', 'B', 'C'].includes(gradeForm.grade))
async function loadTestRequireOptions(force = false) {
  if (testRequireLoaded.value && !force) return
  try {
    const json = await fetchTestRequireOptions()
    if (json.success) {
      testRequireOptions.value = json.data || []
      testRequireLoaded.value = true
    }
  } catch (e) {
    console.error('测试要求选项加载失败:', e)
  }
}
const quickExportPolling = ref(false)
const currentUser = currentUserName
const showGradeDetailModal = ref(false)
const inventoryLoading = ref(false)
const applyTime = ref('')
const isRetestMode = ref(false)
const gradeDescriptions = {
  A: '该应用很容易出事件，游玩的时候可以适当缩短测试时间',
  B: '该应用需要游玩较长时间，或者玩到指定关卡才会出事件,建议拉长到10分钟以上',
  C: '该应用出事件成因不明，如果超时10分钟没有上报，请联系管理员将该应用的评级改为D',
  D: '该应用超时十分钟无法出事件，或者因要求更高的操作系统版本，越狱检测，卡死进不去，需要付费，网络问题无法进入，地区不支持，建议跳过'
}
const form = reactive({
  exception_type: '',
  remark: '',
  recorder: localStorage.getItem('userName') || '',
  record_data: getTodayStr()
})

function trimApplyTime(raw) {
  if (!raw) return ''
  const idx = raw.indexOf('.')
  return idx > -1 ? raw.substring(0, idx) : raw
}

function getTodayStr() {
  const d = new Date()
  const mm = String(d.getMonth() + 1).padStart(2, '0')
  const dd = String(d.getDate()).padStart(2, '0')
  return d.getFullYear() + '-' + mm + '-' + dd
}

function generateCurrentTimestamp() {
  const d = new Date()
  const yyyy = d.getFullYear()
  const mm = String(d.getMonth() + 1).padStart(2, '0')
  const dd = String(d.getDate()).padStart(2, '0')
  const hh = String(d.getHours()).padStart(2, '0')
  const mi = String(d.getMinutes()).padStart(2, '0')
  const ss = String(d.getSeconds()).padStart(2, '0')
  return `${yyyy}-${mm}-${dd}T${hh}:${mi}:${ss}`
}

watch(showGradeModal, (val) => {
  if (val) {
    loadTemplateOptions('冻结理由')
    writeRequireToRemark.value = false
    gradeForm.customRemark = ''
    loadTestRequireOptions()
    gradeRemarkSelect.value = frozenReasonOptions.value.includes(gradeForm.remark) ? gradeForm.remark : ''
  }
})

watch(() => gradeForm.grade, (g) => {
  if (['A', 'B', 'C'].includes(g)) {
    loadTestRequireOptions()
    // A/B/C 的下拉仍只允许选已录入的测试要求内容，非列表值清空避免误带自由文本；
    // 自定义内容走独立的 customRemark 文本框，不受此约束
    if (gradeForm.remark && !testRequireOptions.value.includes(gradeForm.remark)) {
      gradeForm.remark = ''
    }
  } else {
    writeRequireToRemark.value = false
    gradeForm.customRemark = ''
  }
})

function toStorageDate(isoDate) {
  if (!isoDate) return ''
  const parts = isoDate.split('-')
  return parts[0] + '/' + parseInt(parts[1]) + '/' + parseInt(parts[2])
}

// async function fetchDataByName(){
//   const json = await fetchCountByRecorder()
//   if(json.success){
//     alert("用户"+localStorage.getItem('userName') +"今日已入库"+json.data+"条")
//   }else{
//     alert("获取事件数失败，请联系工作人员")
//   }
// }

// async function renderQR(url) {
//   await nextTick()
//   if (url && qrCanvas.value) {
//     try {
//       await QRCode.toCanvas(qrCanvas.value, url, { width: 256, margin: 2, color: { dark: '#000000', light: '#ffffff' } })
//     } catch (e) { console.error('QR码生成失败:', e) }
//   }
// }


function comfirm(){
  if(isSubmit===false&&downloadUrl.value!==null){
    flushDialogVisible.value = true
  }else{
    fetchData()
  }
}

function onFlushConfirmed(){
  flushDialogVisible.value = false
  fetchData()
}

async function fetchData() {
  loading.value = true
  emit('error', '')
  resetState()
  if (retryTimer) { clearTimeout(retryTimer); retryTimer = null }
  retryCount = 0
  try {
    const json = await fetchTask()
    if (json.data) {
      if (json.duplicate) {
        retryCount++
        if (retryCount > MAX_RETRIES) {
          emit('error', '已连续 ' + MAX_RETRIES + ' 次检测到重复URL，请稍后再试')
          duplicateTip.value = ''
          return
        }
        duplicateTip.value = '检测到重复URL（第' + retryCount + '次），正在为您自动刷新...'
        retryTimer = setTimeout(() => fetchData(), 1500)
        return
      }
      retryCount = 0
      duplicateTip.value = ''
      downloadUrl.value = json.data.downloadUrl || ''
      bundleId.value = json.data.bundleId || ''
      appId.value = json.data.appId || ''
      taskId.value = json.data.id ?? null
      applyTime.value = trimApplyTime(json.data.applyTime || '')
      originalCurrentTargetNum.value = json.data.currentTargetNum ?? null
      setTaskStatus(json.data.status)
      isSubmit=false;
      loadGradeInfo(bundleId.value)
      // 去重校验（开启时）：入库前比对测试历史，命中则弹窗让用户决定 重测/刷掉/冻结不入库
      if (dedupEnabled.value && bundleId.value) {
        await checkDuplicateBeforeProcess()
      }
    } else {
      showRetestModal.value = true
    }
  } catch (e) {
    if (e.name === 'AbortError') { emit('error', '请求超时，远程服务器响应太慢') }
    else { emit('error', '请求失败：' + e.message) }
  } finally {
    loading.value = false
  }
}

async function retestFlow() {
  retestLoading.value = true
  resetState()
  isRetestMode.value = true
  try {
    const json = await fetchRetestBundle()
    if (json.success && json.data && json.data.bundleId) {
      showRetestModal.value = false
      bundleId.value = json.data.bundleId
      form.record_data = generateCurrentTimestamp()
      try {
        const jsons = await fetchEvent(bundleId.value)
        if (jsons.success && jsons.data) {
          originalCurrentTargetNum.value = jsons.data.currentTargetNum ?? null
          appId.value = jsons.data.appId || ''
        }
        if (appId.value) {
          const obt = await fetchObtain(appId.value)
          if (obt.success && obt.data) {
            downloadUrl.value = obt.data.downloadUrl || ''
            setTaskStatus(obt.data.status)
          }
        }
        loadGradeInfo(bundleId.value)
      } catch (e) {
        appId.value = '此为复测内容，暂无appid'
        alert('服务器无响应，请联系技术人员')
      }
      isSubmit = false
    } else {
      isRetestMode.value = false
      emit('error', json.message || '获取复测数据失败，Redis中暂无可复测数据')
    }
  } catch (e) {
    isRetestMode.value = false
    emit('error', '复测请求失败：' + e.message)
  } finally {
    retestLoading.value = false
  }
}

function getPast3DaysDates() {
  const dates = []
  const d = new Date()
  for (let i = 0; i < 3; i++) {
    const t = new Date(d)
    t.setDate(d.getDate() - i)
    dates.push(t.getFullYear() + '/' + (t.getMonth() + 1) + '/' + t.getDate())
  }
  return dates
}

async function loadRealtimeStats() {
  try {
    const json = await fetchRealtimeStats()
    if (json.success && json.data) {
      inventoryUnavailable.value = json.data.inventory == null
      inventoryCount.value = json.data.inventory
      todayCount.value = json.data.todayCount ?? 0
      lastRealtimeUpdate.value = new Date().toLocaleTimeString('zh-CN', { hour12: false })
    } else {
      inventoryUnavailable.value = true
    }
  } catch (e) {
    inventoryUnavailable.value = true
  }
}

function startRealtimeRefresh() {
  loadRealtimeStats()
  realtimeTimer = setInterval(loadRealtimeStats, 10000)
}

function stopRealtimeRefresh() {
  if (realtimeTimer) {
    clearInterval(realtimeTimer)
    realtimeTimer = null
  }
}

async function showInventoryCount() {
  inventoryLoading.value = true
  try {
    const json = await fetchInventoryCount()
    if (json.success) {
      alert('当前库存数量：' + json.data)
    } else {
      alert('获取库存失败：' + (json.resultMsg || '未知错误'))
    }
  } catch (e) {
    alert('获取库存请求失败：' + e.message)
  } finally {
    inventoryLoading.value = false
  }
}

// function startPolling() {
//   stopPolling()
//   polling.value = true
//   pollCount.value = 0
//   pollTimer = setInterval(async () => {
//     pollCount.value++
//     try {
//       const json = await fetchTask()
//       if (json.data && !json.duplicate) {
//         stopPolling()
//         downloadUrl.value = json.data.downloadUrl || ''
//         bundleId.value = json.data.bundleId || ''
//         appId.value = json.data.appId || ''
//         originalCurrentTargetNum.value = json.data.currentTargetNum ?? null
//         isSubmit = false
//         if (originalCurrentTargetNum.value <= 1 || originalCurrentTargetNum.value === 0) {
//           alert("初始originalCurrentTargetNum数小于等于1或等于0，后续测试期间可能会没有归因，请注意")
//         }
//       }
//     } catch (e) {
//       console.error('轮询请求失败:', e)
//     }
//   }, 10000)
// }

// function stopPolling() {
//   if (pollTimer) {
//     clearInterval(pollTimer)
//     pollTimer = null
//   }
//   polling.value = false
//   pollCount.value = 0
// }

async function queryEventWithFullMsg() {
  try {
    const data = await fetchEvent(bundleId.value)
    if(data.success){
      alert(JSON.stringify(data, null, 2))
    }
  }catch (e) {
    alert('服务器无响应，请联系技术人员')
  }
}

async function queryEvent() {
  if (!bundleId.value) return
  eventLoading.value = true
  emit('error', '')
  eventResult.value = ''; newCurrentTargetNum.value = null; attributions.value = []; eventId.value = null; frozenMsg.value = ''
  currentVersion.value = ''; checkVerion.value = ''; versionMismatch.value = false; stopDeliveryMsg.value = ''
  versionForm.appId = ''; versionForm.bundleId = ''; versionForm.checkVersion = ''
  lastReportTime.value = ''
  try {
    const [eventJson, attrResults] = await Promise.all([
      fetchEvent(bundleId.value),
      fetchAllAttributions(bundleId.value)
    ])
    if (eventJson.success && eventJson.data) {
      const newCurrent = eventJson.data.currentTargetNum
      eventId.value = eventJson.data.id ?? null
      currentVersion.value = eventJson.data.currentVersion || ''
      checkVerion.value = eventJson.data.checkVerion || ''
      if (currentVersion.value && checkVerion.value && currentVersion.value !== checkVerion.value) {
        versionMismatch.value = true
        versionForm.appId = eventJson.data.appId || appId.value
        versionForm.bundleId = eventJson.data.bundleId || bundleId.value
        versionForm.checkVersion = eventJson.data.checkVerion || ''
      } else {
        versionMismatch.value = false
      }
      if (originalCurrentTargetNum.value !== null) {
        if (newCurrent !== originalCurrentTargetNum.value) {
          eventResult.value = 'has_event'
          newCurrentTargetNum.value = newCurrent
          form.exception_type = '正常'
        } else {
          // currentTargetNum 未变化本应判为“无事件”，但若四个归因接口存在 createTime
          // 与本机时间误差一小时以内的记录，说明是刚产生的事件，改判为“有事件 · 正常”
          if (hasRecentAttributionEvent(attrResults)) {
            eventResult.value = 'has_event'
            newCurrentTargetNum.value = newCurrent
            form.exception_type = '正常'
          } else {
            eventResult.value = 'no_event'
          }
        }
      } else {
        newCurrentTargetNum.value = newCurrent
        if (newCurrent != null && newCurrent > 0) {
          eventResult.value = 'has_event'
          form.exception_type = '正常'
        } else {
          eventResult.value = 'no_event'
        }
      }
    } else {
      emit('error', '事件接口返回异常：' + (eventJson.resultMsg || '未知错误'))
    }
    const found = []
    for (const { type, json } of attrResults) {
      if (json.success && json.data) {
        if (Array.isArray(json.data) && json.data.length > 0) {
          found.push(type)
        } else if (!Array.isArray(json.data) && Object.keys(json.data).length > 0) {
          found.push(type)
        }
      }
    }
    attributions.value = found
    let lrt = ''
    const appflyerResult = attrResults.find(r => r.type === 'appflyer')
    if (appflyerResult && appflyerResult.json.success && Array.isArray(appflyerResult.json.data) && appflyerResult.json.data.length > 0) {
      lrt = appflyerResult.json.data[appflyerResult.json.data.length - 1].lastReportTime || ''
    }
    if (!lrt) {
      for (const { json } of attrResults) {
        if (json.success && Array.isArray(json.data) && json.data.length > 0) {
          lrt = json.data[json.data.length - 1].lastReportTime || ''
          if (lrt) break
        }
      }
    }
    lastReportTime.value = lrt
    if (!isRetestMode.value) {
      if (currentUserRole.value !== 'DEVELOPER') {
        form.record_data = applyTime.value || lrt
      } else {
        if (dateSource.value === 'applyTime') form.record_data = applyTime.value || lrt
        else form.record_data = getTodayStr()
      }
    }

  }  catch (e) {
    emit('error', '事件查询失败：' + e.message)
  } finally {
    if (isRetestMode.value) {
      form.record_data = generateCurrentTimestamp()
    }
    eventLoading.value = false
  }
}

function resetState() {
  downloadUrl.value = '';
  bundleId.value = '';
  originalCurrentTargetNum.value = null
  eventResult.value = '';
  newCurrentTargetNum.value = null;
  attributions.value = []
  eventId.value = null;
  frozenMsg.value = '';
  taskId.value = null;
  duplicateTip.value = '';
  dateSource.value = 'applyTime'
  saveMsg.value = ''
  applyTime.value = ''
  lastReportTime.value = ''
  recordSubmitted.value = false
  isRetestMode.value = false
  form.exception_type = '';
  form.remark = '';
  form.recorder = localStorage.getItem('userName') || '';
  form.record_data = getTodayStr()
  isFrozen.value=''
  frozenDone.value = false
  frozenReasonSelect.value = ''
  frozenReasonText.value = ''
  frozenForm.bundleId = ''
  frozenForm.id = null
  frozenForm.remark = ''
  gradeData.value = null
  currentVersion.value = ''
  checkVerion.value = ''
  versionMismatch.value = false
  stopDeliveryMsg.value = ''
  resetTaskStatus()
  versionForm.appId = ''; versionForm.bundleId = ''; versionForm.checkVersion = ''
  gradeForm.grade = ''; gradeForm.remark = ''; gradeForm.customRemark = ''
  gradeRemarkSelect.value = ''
  writeRequireToRemark.value = false
  // 去重弹窗状态：切任务时一并收干净，避免上一条重复提示残留
  showDedupModal.value = false
  dedupInfo.value = null
  dedupReasonText.value = ''
  dedupFrozenLoading.value = false
  // 轮询自动入库：切任务/刷新时清干净，防止定时器与评级等待态残留
  if (pollTickTimer) { clearTimeout(pollTickTimer); pollTickTimer = null }
  pollActive.value = false
  pollCount.value = 0
  pollRemain = 0
  pollAwaitGrade = false
}

function generateSubmissionId() {
  const bytes = new Uint8Array(16)
  crypto.getRandomValues(bytes)
  return Array.from(bytes)
      .map(b => b.toString(16).padStart(2, '0'))
      .join('')
}

// async function doFrozen() {
//   if (!taskId.value) return
//   frozenLoading.value = true; emit('error', '')
//   try {
//     const json = await fetchFrozen(taskId.value)
//     if (json.success) {
//       frozenMsg.value = json.resultMsg || '操作完成'
//       isFrozen.value=',已冻结'
//     }
//     else {
//       emit('error', '冻结接口返回异常：' + (json.resultMsg || '未知错误'))
//     }
//   } catch (e) {
//     emit('error', '冻结请求失败：' + e.message)
//   }
//   finally {
//     frozenLoading.value = false
//   }
// }

async function doFrozen() {
  if (isTaskFrozen.value) { frozenMsg.value = '该应用已被冻结，无法二次冻结'; return }
  if (frozenDone.value) return
  if (!taskId.value) return
  const remark = frozenReasonText.value.trim() || frozenReasonSelect.value
  if (!remark) { emit('error', '请选择或填写冻结理由'); return }
  frozenLoading.value = true; emit('error', '')
  frozenForm.bundleId = bundleId.value
  frozenForm.id = taskId.value != null ? Number(taskId.value) : 0
  frozenForm.remark = remark
  try {
    // 仅通过 /api/proxy/frozen/v2 上传冻结数据
    let v2Ok = false
    let v2Msg = ''
    try {
      const frozenJson = await uploadFrozenV2({
        bundleId: frozenForm.bundleId,
        id: frozenForm.id,
        remark: frozenForm.remark
      })
      v2Ok = !!frozenJson.success
      v2Msg = frozenJson.message || ''
    } catch (e) {
      v2Ok = false
    }
    if (v2Ok) {
      frozenDone.value = true
      frozenMsg.value = v2Msg || '冻结成功'
      isFrozen.value = ',已冻结'
      autoFlowDone = false   // 本次冻结成功后，允许自动评级入库执行一次
    } else {
      frozenMsg.value = '冻结失败' + (v2Msg ? '：' + v2Msg : '')
    }
  } finally {
    frozenLoading.value = false
  }
}

const STATUS_CHECK_DELAY = 800
let statusCheckTimer = null

async function silentRefreshTaskStatus() {
  if (!bundleId.value) return
  try {
    const json = await fetchEvent(bundleId.value)
    if (!json || !json.success || !json.data) {
      console.warn('静默校验应用状态失败：', json && (json.resultMsg || json.message))
      return
    }
    if (json.data.status === undefined || json.data.status === null) {
      console.warn('事件接口未返回 status 字段，保留当前应用状态显示')
      return
    }
    setTaskStatus(json.data.status)
    statusCheckedAt.value = generateCurrentTimestamp().split('T')[1]
  } catch (e) {
    console.warn('静默校验应用状态异常：', e.message)
  }
}

watch(frozenDone, (val) => {
  if (!val) return
  if (statusCheckTimer) clearTimeout(statusCheckTimer)
  statusCheckTimer = setTimeout(() => {
    statusCheckTimer = null
    silentRefreshTaskStatus()
  }, STATUS_CHECK_DELAY)
})

// ===== 入库后是否自动刷新下一条（AutoMode 页面顶部可切换） =====
// 抽出成一个小工具，供轮询命中事件、评级弹窗后自动入库、冻结自动化三处链路复用；
// pauseAutoRefresh=true 时仅显示提示文案、不排定 fetchData，用户可继续手动点"刷新数据"。
function scheduleNextFetch({ msgRef, okText, pausedText, delay = 1000 }) {
  if (pauseAutoRefresh.value) {
    if (msgRef && pausedText) msgRef.value = pausedText
    return
  }
  if (msgRef && okText) msgRef.value = okText
  setTimeout(() => { fetchData() }, delay)
}

// ===== 冻结后自动化：自动评级(D) + 自动入库 =====
// 防重入标志：每次冻结成功后由 doFrozen 重置为 false，此处执行后置 true，确保同一次冻结只跑一遍
let autoFlowDone = false

async function runAutoFlow() {
  if (autoFlowDone) return
  if (!bundleId.value) return
  autoFlowDone = true
  // 若轮询正在进行，先停掉，避免冻结自动化与轮询同时触发 fetchData 造成任务被拉两次
  if (pollActive.value) stopPolling('检测到应用被冻结，轮询已让位给「冻结 → 评级 → 入库 → 刷新」自动化')
  const reason = (frozenReasonText.value.trim() || frozenReasonSelect.value || '').trim()

  // —— 第 1 步：评级 ——
  // 先看应用当前有没有评级：已有 D → 跳过；无评级 / A / B / C → 统一设为 D，测试要求与冻结理由一致
  try {
    await loadGradeInfo(bundleId.value)
  } catch (e) {
    console.warn('自动评级前查询评级失败：', e.message)
  }
  const curGrade = gradeData.value && gradeData.value.grade
  if (curGrade === 'D') {
    frozenMsg.value = '冻结成功：已有 D 评级，跳过评级，正在自动入库…'
  } else {
    try {
      const gjson = await saveAppGrade(bundleId.value, 'D', currentUserName.value, reason)
      if (gjson && gjson.success) {
        // 同步组件内的评级展示（参照 submitGrade 成功分支）
        gradeData.value = { grade: 'D', recorder: currentUserName.value, remark: reason }
        bundleIdAlreadyGraded.value = true
        frozenMsg.value = '冻结成功：已自动评级 D，正在入库…'
      } else {
        frozenMsg.value = '自动评级失败：' + ((gjson && (gjson.message || gjson.resultMsg)) || '未知错误') + '，仍继续入库'
      }
    } catch (e) {
      frozenMsg.value = '自动评级异常：' + e.message + '，仍继续入库'
    }
  }

  // —— 第 2 步：入库 ——
  // 异常类型：冻结理由若在「异常类型」列表中则直接选用，否则一律选「其他」
  if (!recordSubmitted.value) {
    try {
      await loadTemplateOptions('异常类型')
      form.exception_type = exceptionOptions.value.includes(reason) ? reason : '其他'
      await saveToMySQL({ silent: true })
      if (recordSubmitted.value) {
        // —— 第 3 步：自动刷新下一条（可被"暂停自动刷新"开关拦截） ——
        scheduleNextFetch({
          msgRef: frozenMsg,
          okText: '冻结后自动评级并入库完成（异常类型：' + form.exception_type + '），1 秒后自动刷新下一条任务…',
          pausedText: '冻结后自动评级并入库完成（异常类型：' + form.exception_type + '）。已暂停自动刷新，请手动点击"刷新数据"拉取下一条任务'
        })
      } else {
        emit('error', '自动入库未完成，请手动检查后重试')
      }
    } catch (e) {
      emit('error', '自动入库异常：' + e.message)
    }
  } else {
    // recordSubmitted 已为 true（例如手动已经点过入库按钮）：仅补上自动刷新
    scheduleNextFetch({
      msgRef: frozenMsg,
      okText: '入库已完成，1 秒后自动刷新下一条任务…',
      pausedText: '入库已完成。已暂停自动刷新，请手动点击"刷新数据"拉取下一条任务'
    })
  }
}

// 触发时机：应用状态被确认为「已冻结」(status=-1) 时执行。
// 守卫：① 自动化开关开启；② 必须是本次会话亲自点击冻结成功(frozenDone)，
//        避免"进入页面时应用本就已冻结"造成误触发。
watch(isTaskFrozen, (frozen) => {
  if (!frozen) return
  if (!autoFlowEnabled.value) return
  if (!frozenDone.value) return
  runAutoFlow()
})

// ===== 测试历史：入库成功后写一条（每人 200 条 / 每条独立 TTL），字段与落库 MySQL 一致 =====
async function recordToTestHistory(remark, recordData) {
  try {
    const payload = {
      URL: downloadUrl.value,
      bundleId: bundleId.value,
      ascribe: (attributions.value || []).join(';'),
      event_number: newCurrentTargetNum.value,
      exception_type: form.exception_type.trim(),
      record_data: recordData || form.record_data,
      recorder: form.recorder || currentUserName.value,
      remark: remark || '',
      applyTime: applyTime.value || '',
      ttlSeconds: testHistoryTtl.value
    }
    await saveTestHistory(payload)
  } catch (e) {
    // 测试历史写入失败绝不能阻断主流程，仅静默告警
    console.warn('写入测试历史失败：', e.message)
  }
}

// ===== 去重：入库前比对测试历史，命中则弹窗由用户决策（仅 AutoMode + 开启去重开关时生效） =====
async function checkDuplicateBeforeProcess() {
  if (!bundleId.value) return
  try {
    const json = await testHistoryDuplicateCheck(bundleId.value)
    if (json && json.success && json.data && json.data.duplicate) {
      const d = json.data
      dedupInfo.value = {
        bundleId: (d.entry && d.entry.bundleId) || bundleId.value,
        count: d.count ?? 1,
        lastApplyTime: d.lastApplyTime || (d.entry && d.entry.applyTime) || '',
        lastCreateTime: d.lastCreateTime || '',
        intervalText: d.intervalText || formatDedupInterval(d.lastCreateTime),
        downloadUrl: downloadUrl.value
      }
      dedupReasonText.value = ''
      showDedupModal.value = true
    }
  } catch (e) {
    console.warn('去重校验失败：', e.message)
  }
}

// 依据上次写入时间(createTime ms)计算"距今间隔"文案，兜底用（后端若返回 intervalText 则优先使用）
function formatDedupInterval(createTimeMs) {
  const ts = Number(createTimeMs)
  if (!ts) return '-'
  const diff = Date.now() - ts
  if (diff < 0) return '刚刚'
  const min = Math.floor(diff / 60000)
  if (min < 1) return '1 分钟内'
  if (min < 60) return min + ' 分钟前'
  const hr = Math.floor(min / 60)
  if (hr < 24) return hr + ' 小时' + (min % 60 ? ' ' + (min % 60) + ' 分钟前' : '前')
  const day = Math.floor(hr / 24)
  return day + ' 天' + (hr % 24 ? ' ' + (hr % 24) + ' 小时前' : '前')
}

function onDedupRetest() {
  // 重新测试：关闭弹窗，保留当前任务继续正常流程（不改变已加载的数据）
  showDedupModal.value = false
  dedupInfo.value = null
  dedupReasonText.value = ''
}

function onDedupDiscard() {
  // 刷掉：不入库、不需要密码，直接拉取下一条任务
  showDedupModal.value = false
  dedupInfo.value = null
  dedupReasonText.value = ''
  fetchData()
}

async function onDedupFreezeNoInsert() {
  const reason = dedupReasonText.value.trim()
  if (!reason) { emit('error', '「冻结不入库」需要先填写冻结理由'); return }
  if (!taskId.value) { emit('error', '当前任务缺少 taskId，无法冻结'); return }
  dedupFrozenLoading.value = true
  // 提前阻断后续自动入库链：标记本次已"处理完成"，runAutoFlow / 手动入库都不会再 insert
  recordSubmitted.value = true
  autoFlowDone = true
  try {
    const frozenJson = await uploadFrozenV2({
      bundleId: bundleId.value,
      id: Number(taskId.value),
      remark: reason
    })
    if (frozenJson && frozenJson.success) {
      frozenDone.value = true
      isFrozen.value = ',已冻结'
      frozenMsg.value = '去重冻结成功（未入库）'
      // 评级 D（与冻结理由一致），失败不阻断刷新
      try {
        await loadGradeInfo(bundleId.value)
        const curGrade = gradeData.value && gradeData.value.grade
        if (curGrade !== 'D') {
          const gjson = await saveAppGrade(bundleId.value, 'D', currentUserName.value, reason)
          if (gjson && gjson.success) {
            gradeData.value = { grade: 'D', recorder: currentUserName.value, remark: reason }
            bundleIdAlreadyGraded.value = true
          }
        } else {
          bundleIdAlreadyGraded.value = true
        }
      } catch (e) {
        console.warn('去重冻结后评级 D 失败：', e.message)
      }
      showDedupModal.value = false
      dedupInfo.value = null
      dedupReasonText.value = ''
      // 直接刷新下一条（跳过入库，尊重"暂停自动刷新"门控）
      scheduleNextFetch({
        msgRef: frozenMsg,
        okText: '已冻结并评级 D（去重·未入库），1 秒后自动刷新下一条…',
        pausedText: '已冻结并评级 D（去重·未入库）。已暂停自动刷新，请手动点击"刷新数据"拉取下一条任务'
      })
    } else {
      // 冻结失败：解除阻断，允许用户重试
      recordSubmitted.value = false
      autoFlowDone = false
      emit('error', '冻结失败：' + ((frozenJson && (frozenJson.message || frozenJson.resultMsg)) || '未知错误'))
    }
  } catch (e) {
    recordSubmitted.value = false
    autoFlowDone = false
    emit('error', '冻结请求失败：' + e.message)
  } finally {
    dedupFrozenLoading.value = false
  }
}

async function saveToMySQL(opts) {
  // 自动化流程以 { silent: true } 调用时抑制阻塞式 alert；手动入库不受影响
  const silent = !!(opts && opts.silent === true)
  // Deleted:emit('record-saved')
  if (recordSubmitted.value) return
  if (!form.exception_type.trim()) { emit('error', '请选择异常类型'); return }
  if (saving.value) return
  saving.value = true; saveMsg.value = ''
  try {
    if (newCurrentTargetNum.value === 0 || newCurrentTargetNum.value === null) {
      attributions.value = []
      if (!silent) alert('无新增事件token，即使原本的token有归因，也不会被设置在字段内')
    }
    let finalRemark = ''
    if (eventResult.value === 'no_event') {
      const frozenVal = frozenReasonText.value.trim()
      const forbidden = frozenRemarkForbidden.value || []
      // Bug 修复：只要冻结理由「包含」任一屏蔽词（子串匹配）就不写入备注，
      // 旧逻辑 forbidden.includes(frozenVal) 只在整条完全等于某屏蔽词时才拦截，含屏蔽词的自定义理由会被漏写进备注。
      const hitForbidden = forbidden.some(w => w && frozenVal.includes(w))
      if (frozenVal && !hitForbidden) {
        finalRemark = frozenVal
      }
    } else {
      finalRemark = form.remark.trim()
    }
    // 评级弹窗开启"将测试要求写入数据条备注"时（仅 A/B/C 生效）：用生效测试要求覆盖记录备注
    // 生效值：A/B/C 优先取自定义文本框 customRemark，其次取下拉 remark
    const effGradeRemark = isABCGrade.value
        ? (gradeForm.customRemark.trim() || gradeForm.remark.trim())
        : gradeForm.remark.trim()
    if (writeRequireToRemark.value && isABCGrade.value && effGradeRemark) {
      finalRemark = effGradeRemark
    }
    if (isFrozen.value) {
      finalRemark += isFrozen.value
    }
    if (newCurrentTargetNum.value > 0 && attributions.value.length === 0) {
      finalRemark += ',无事件归因'
    }
    if (isRetestMode.value) {
      form.record_data = generateCurrentTimestamp()
    }

    const finalRecordData = form.record_data.includes('T')
        ? form.record_data
        : form.record_data.includes('/')
            ? form.record_data
            : toStorageDate(form.record_data)

    // ===== 自动停止二次下发（仅 AutoMode 自动化入库链 silent=true 生效）=====
    // 开启该设置且检测到版本不一致时，先自动点掉「停止二次下发」，点成功才继续入库；失败则中止本次自动入库。
    if (silent && autoStopDelivery.value && versionMismatch.value) {
      const svAppId = versionForm.appId || appId.value
      const svCheck = checkVerion.value || versionForm.checkVersion
      if (!svAppId || !svCheck) {
        emit('error', '版本不一致需先停止二次下发，但缺少 appId/待校验版本，已中止自动入库')
        return
      }
      try {
        const sjson = await stopSecondDelivery(svAppId, svCheck)
        if (!sjson || !sjson.success) {
          emit('error', '自动停止二次下发失败，已中止入库：' + ((sjson && sjson.message) || '未知错误'))
          return
        }
        versionMismatch.value = false
        stopDeliveryMsg.value = '已自动停止二次下发，继续入库'
      } catch (e) {
        emit('error', '自动停止二次下发异常，已中止入库：' + e.message)
        return
      }
    }

    const json = await insertRecord({
      URL: downloadUrl.value,
      bundleId: bundleId.value,
      ascribe: (attributions.value || []).join(';'),
      appId: appId.value,
      taskId: taskId.value,
      event_number: newCurrentTargetNum.value,
      exception_type: form.exception_type.trim(),
      record_data: finalRecordData,
      recorder: form.recorder,
      remark: finalRemark,
      isOutput: 0,
      submissionId: generateSubmissionId()
    })
    if (json.success) {
      recordSubmitted.value = true
      isSubmit = true
      emit('record-saved')
      // 入库成功 → 写一条测试历史（每人 200 条 / 每条独立 TTL），字段与落库 MySQL 数据条目一致
      recordToTestHistory(finalRemark, finalRecordData)
    } else {
      emit('error', json.message || '入库失败')
    }
  } catch (e) {
    emit('error', '入库请求失败：' + e.message)
  } finally {
    saving.value = false
  }
}

function startTimer() {
  if (!timerSeconds.value || timerSeconds.value < 1) return
  timerCountdown.value = timerSeconds.value
  timerMsg.value = '将在 ' + timerCountdown.value + ' 秒后自动查询事件'
  timerInterval = setInterval(() => {
    timerCountdown.value--
    if (timerCountdown.value <= 0) {
      clearInterval(timerInterval)
      timerInterval = null
      timerCountdown.value = 0
      timerMsg.value = '定时已到，正在自动查询事件...'
      queryEvent().then(() => {
        timerMsg.value = '✅ 定时查询已完成'
        setTimeout(() => {
          timerMsg.value = '计时结束后内容会在这里显示'
        }, 5000);
      })
    }
  }, 1000)
}

function cancelTimer() {
  if (timerInterval) {
    clearInterval(timerInterval)
    timerInterval = null
  }
  timerCountdown.value = 0
  timerMsg.value = ''
}

// ===== 轮询自动入库 =====
// 与"一次性倒计时"互斥：Setting 的 autoPollEnabled 为 true 时启用轮询逻辑
let pollTickTimer = null
let pollRemain = 0
let pollAwaitGrade = false

function startPolling() {
  if (pollActive.value) return
  if (!bundleId.value) { emit('error', '当前无 bundleId，无法启动轮询'); return }
  if (!autoPollInterval.value || autoPollInterval.value < 1) { emit('error', '轮询间隔无效'); return }
  if (!autoPollMaxCount.value || autoPollMaxCount.value < 1) { emit('error', '最大轮询次数无效'); return }
  emit('error', '')
  // 轮询启动前把一次性倒计时收掉，避免二者抢用 timerCountdown/timerMsg
  if (timerInterval) { clearInterval(timerInterval); timerInterval = null }
  pollActive.value = true
  pollCount.value = 0
  beginNextPollTick()
}

function beginNextPollTick() {
  if (!pollActive.value) return
  pollCount.value++
  pollRemain = autoPollInterval.value
  timerCountdown.value = pollRemain
  timerMsg.value = `轮询第 ${pollCount.value}/${autoPollMaxCount.value} 次：${pollRemain}s 后查询事件…`
  scheduleTickDown()
}

function scheduleTickDown() {
  if (!pollActive.value) return
  pollTickTimer = setTimeout(async () => {
    pollTickTimer = null
    if (!pollActive.value) return
    pollRemain--
    timerCountdown.value = pollRemain
    if (pollRemain <= 0) {
      await runPollTick()
    } else {
      timerMsg.value = `轮询第 ${pollCount.value}/${autoPollMaxCount.value} 次：${pollRemain}s 后查询事件…`
      scheduleTickDown()
    }
  }, 1000)
}

async function runPollTick() {
  if (!pollActive.value) return
  timerMsg.value = `轮询第 ${pollCount.value}/${autoPollMaxCount.value} 次：正在查询事件…`
  await queryEvent()
  if (!pollActive.value) return
  if (eventResult.value === 'has_event') {
    await handlePollingHasEvent()
    return
  }
  if (pollCount.value >= autoPollMaxCount.value) {
    stopPolling(`轮询结束：已达最大次数 ${autoPollMaxCount.value}，仍未发现事件`)
    return
  }
  beginNextPollTick()
}

async function handlePollingHasEvent() {
  stopPolling('')
  // 拉取最新评级（fetchData 时已 loadGradeInfo，这里再 await 一次保证不是陈旧数据）
  try { await loadGradeInfo(bundleId.value) } catch (e) { console.warn('轮询评级查询失败：', e.message) }
  const g = gradeData.value && gradeData.value.grade
  if (g && g !== 'D') {
    timerMsg.value = '轮询命中事件，已有 ' + g + ' 评级，正在自动入库…'
    // queryEvent has_event 分支已把 exception_type 设为"正常"，此处兜底
    if (!form.exception_type) form.exception_type = '正常'
    await saveToMySQL({ silent: true })
    if (recordSubmitted.value) {
      scheduleNextFetch({
        msgRef: timerMsg,
        okText: '已自动入库，1 秒后刷新下一条任务…',
        pausedText: '已自动入库。已暂停自动刷新，请手动点击"刷新数据"拉取下一条任务'
      })
    } else {
      emit('error', '自动入库未完成，请手动确认后重试')
    }
  } else {
    // 无评级 或 评级为 D → 弹出评级窗；submitGrade 挂钩在成功后自动入库并刷新下一条
    pollAwaitGrade = true
    gradeForm.grade = ''
    gradeForm.remark = ''
    gradeRemarkSelect.value = ''
    showGradeModal.value = true
    timerMsg.value = (g === 'D' ? '当前评级为 D，' : '应用尚未评级，') + '请在弹窗中完成评级，系统将自动入库并刷新下一条任务'
  }
}

function stopPolling(msg) {
  pollActive.value = false
  if (pollTickTimer) { clearTimeout(pollTickTimer); pollTickTimer = null }
  pollRemain = 0
  timerCountdown.value = 0
  if (msg) timerMsg.value = msg
}

function cancelGradeModal() {
  showGradeModal.value = false
  gradeMsg.value = ''
  if (pollAwaitGrade) {
    pollAwaitGrade = false
    timerMsg.value = '已取消评级，本轮轮询中止'
    emit('error', '已取消评级，请手动处理该应用')
  }
}

async function loadGradeInfo(bundleId) {
  if (!bundleId) return
  gradeLoading.value = true
  gradeData.value = null
  bundleIdAlreadyGraded.value = false
  try {
    const json = await fetchAppGrade(bundleId)
    if (json.success && json.data) {
      gradeData.value = json.data
      bundleIdAlreadyGraded.value = json.data.bundleIdAlreadyGraded === true
    }
  } catch (e) {
    console.error('评级查询失败:', e)
    emit('error', '评级查询失败：' + e.message)
  } finally {
    gradeLoading.value = false
  }
}

async function submitGrade() {
  if (!gradeForm.grade) {
    gradeMsg.value = '❌ 请选择评级等级（A/B/C/D）'
    return
  }
  if (!bundleId.value) {
    gradeMsg.value = '❌ 当前无有效的 Bundle ID'
    return
  }
  gradeSaving.value = true
  gradeMsg.value = ''
  const effectiveRemark = isABCGrade.value
      ? (gradeForm.customRemark.trim() || gradeForm.remark.trim())
      : gradeForm.remark.trim()
  try {
    const json = await saveAppGrade(
        bundleId.value,
        gradeForm.grade,
        currentUserName.value,
        effectiveRemark
    )
    if (json.success) {
      gradeMsg.value = '✅ ' + (json.message || '评级保存成功')
      gradeData.value = { grade: gradeForm.grade, recorder: currentUserName.value, remark: effectiveRemark }
      bundleIdAlreadyGraded.value = true
      // 若本次评级来自"轮询命中事件"链路，弹窗关闭后立即自动入库并 1s 后拉下一条
      const fromPolling = pollAwaitGrade
      setTimeout(async () => {
        showGradeModal.value = false
        gradeMsg.value = ''
        if (fromPolling) {
          pollAwaitGrade = false
          timerMsg.value = '评级完成，正在自动入库…'
          if (!form.exception_type) form.exception_type = '正常'
          await saveToMySQL({ silent: true })
          if (recordSubmitted.value) {
            scheduleNextFetch({
              msgRef: timerMsg,
              okText: '已自动入库，1 秒后刷新下一条任务…',
              pausedText: '已自动入库。已暂停自动刷新，请手动点击"刷新数据"拉取下一条任务'
            })
          } else {
            emit('error', '评级已保存，但自动入库未完成，请手动确认')
          }
        }
      }, 1500)
    } else {
      gradeMsg.value = '❌ ' + (json.message || '评级保存失败')
    }
  } catch (e) {
    gradeMsg.value = '❌ 评级请求失败：' + e.message
  } finally {
    gradeSaving.value = false
  }
}

async function stopDelivery() {
  if (!appId.value || !checkVerion.value) {
    emit('error', '缺少 appId 或待校验版本，无法停止二次下发')
    return
  }
  stopDeliveryLoading.value = true
  stopDeliveryMsg.value = ''
  emit('error', '')
  try {
    const json = await stopSecondDelivery(appId.value, checkVerion.value)
    if (json.success) {
      versionMismatch.value = false
      stopDeliveryMsg.value = '已停止该应用二次下发'
    } else {
      emit('error', '停止二次下发失败：' + (json.message || '未知错误'))
    }
  } catch (e) {
    emit('error', '停止二次下发请求失败：' + e.message)
  } finally {
    stopDeliveryLoading.value = false
  }
}

// async function loadQuickExportCount() {
//   try {
//     const json = await fetchUnexportedByUser(currentUser.value)
//     if (json.success && json.data) {
//       quickExportCount.value = json.data.total || 0
//     }
//   } catch (e) { /* silent */ }
// }
//
// async function doQuickExport() {
//   if (quickExportLoading.value || quickExportPolling.value) return
//   quickExportLoading.value = true
//   quickExportMsg.value = ''
//   quickExportMsgSuccess.value = false
//   quickExportFileReady.value = false
//   quickExportFileName.value = ''
//   try {
//     const json = await executeExportByUser(currentUser.value)
//     quickExportMsgSuccess.value = json.success
//     quickExportMsg.value = json.message || ''
//     if (json.success) {
//       quickExportFileName.value = json.data?.fileName || ''
//       startQuickExportPolling()
//     }
//   } catch (e) {
//     quickExportMsgSuccess.value = false
//     quickExportMsg.value = '导出请求失败：' + e.message
//   } finally {
//     quickExportLoading.value = false
//   }
// }

// function startQuickExportPolling() {
//   quickExportPolling.value = true
//   quickExportPollTimer = setInterval(async () => {
//     try {
//       const json = await fetchExportStatus(currentUser.value)
//       if (json.success && json.data?.ready) {
//         stopQuickExportPolling()
//         quickExportFileReady.value = true
//         quickExportFileName.value = json.data.fileName || quickExportFileName.value
//         loadQuickExportCount()
//       }
//     } catch (e) { /* ignore */ }
//   }, 2000)
// }

// function stopQuickExportPolling() {
//   quickExportPolling.value = false
//   if (quickExportPollTimer) { clearInterval(quickExportPollTimer); quickExportPollTimer = null }
// }
//
// function doQuickExportDownload() {
//   const url = getExportDownloadUrl(currentUser.value)
//   const a = document.createElement('a')
//   a.href = url
//   a.download = quickExportFileName.value
//   document.body.appendChild(a)
//   a.click()
//   document.body.removeChild(a)
//   setTimeout(() => {
//     quickExportFileReady.value = false
//     quickExportFileName.value = ''
//     quickExportMsg.value = '✅ 文件已下载'
//     quickExportMsgSuccess.value = true
//   }, 1500)
// }

onUnmounted(() => {
  cancelTimer()
  stopRealtimeRefresh()
  if (retryTimer) { clearTimeout(retryTimer); retryTimer = null }
  if (statusCheckTimer) { clearTimeout(statusCheckTimer); statusCheckTimer = null }
  if (pollTickTimer) { clearTimeout(pollTickTimer); pollTickTimer = null }
  pollActive.value = false
  pollAwaitGrade = false
})

// keep-alive 切走：轮询和评级等待都要停掉，避免后台悄悄入库或残留弹窗状态
onDeactivated(() => {
  if (pollActive.value) stopPolling('已切换到其它页面，轮询自动停止')
  else if (pollTickTimer) { clearTimeout(pollTickTimer); pollTickTimer = null }
  pollAwaitGrade = false
})

// 用户在 Setting 里关闭"轮询自动入库"时，正在跑的轮询需要收尾
watch(autoPollEnabled, (val) => {
  if (!val && pollActive.value) {
    stopPolling('轮询自动入库已在设置中关闭，轮询停止')
  }
})

onMounted(() => {
      timerMsg.value='计时结束后内容会在这里显示'
      startRealtimeRefresh()
    }
)
onMounted(() => { preloadAllTemplateOptions() })

watch(downloadUrl, async (val) => { await nextTick(); renderQRToCanvas(qrCanvas.value, val) })
</script>
