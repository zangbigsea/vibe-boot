<template>
  <el-dialog
    v-model="visible"
    width="356px"
    :close-on-click-modal="false"
    :close-on-press-escape="true"
    :show-close="true"
    class="vb-captcha-dialog"
    @opened="mountTac"
    @closed="handleClosed"
  >
    <template #header>
      <div class="captcha-header">
        <span class="captcha-shield">
          <el-icon><Lock /></el-icon>
        </span>
        <div>
          <div class="captcha-title">安全验证</div>
          <div class="captcha-desc">{{ tipText }}</div>
        </div>
      </div>
    </template>

    <div class="captcha-stage" :data-type="currentType">
      <div id="vibeboot-tac-container" class="tac-host" />
      <div v-if="statusText" class="captcha-status" :class="{ 'is-error': isError }">
        {{ statusText }}
      </div>
    </div>

    <template #footer>
      <div class="captcha-footer">
        <span class="captcha-footnote">验证通过后将自动登录</span>
        <el-button size="small" link type="primary" icon="Refresh" @click="reloadCaptcha">
          换一张
        </el-button>
      </div>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
/**
 * 行为图像验证码弹窗组件：
 * 封装本地内置 Tianai TAC 1.5.5 SDK，保留底层 300×180 坐标空间并深度定制卡片、滑轨与文字点选外观，
 * 支持滑块（SLIDER）、旋转（ROTATE）、拼接（CONCAT）与文字点选（WORD_IMAGE_CLICK）随机题型验证。
 */
import { computed, nextTick, onBeforeUnmount, ref } from 'vue'
import { authApi, type ImageCaptchaChallenge } from '../api/auth'

interface TacInstance {
  init: () => void
  reloadCaptcha: () => void
  destroyWindow: () => void
}

interface TacSendParams {
  url: string
  method: string
  data?: { id?: string; data?: unknown }
}

interface TacConfigOptions {
  bindEl: string
  requestCaptchaDataUrl: string
  validCaptchaUrl: string
  validSuccess: (res: { code: number; data?: { challengeId?: string; token?: string } }) => void
  validFail: (res: { code: number; msg?: string }) => void
  btnRefreshFun?: () => void
  btnCloseFun?: () => void
}

interface TacWindow extends Window {
  CaptchaConfig?: new (opts: TacConfigOptions) => TacConfigOptions & {
    doSendRequest?: (params: TacSendParams) => Promise<unknown>
  }
  TAC?: new (config: TacConfigOptions, style?: Record<string, unknown>) => TacInstance
}

const props = defineProps<{
  modelValue: boolean
}>()

const emit = defineEmits<{
  (e: 'update:modelValue', val: boolean): void
  (e: 'verified', token: string): void
  (e: 'cancel'): void
}>()

const visible = computed({
  get: () => props.modelValue,
  set: (v: boolean) => emit('update:modelValue', v)
})

const tipText = ref('请按图片提示完成安全验证')
const statusText = ref('')
const isError = ref(false)
const currentType = ref('')

let tacInstance: TacInstance | null = null
let currentChallengeId = ''

const typeTips: Record<string, string> = {
  SLIDER: '拖动滑块，使拼图块与背景缺口完全重合',
  ROTATE: '拖动滑块，将旋转图像调整至水平正立位置',
  CONCAT: '拖动滑块，使上下两部分错位图像对齐',
  WORD_IMAGE_CLICK: '请按顺序依次点击图中对应汉字，完成后点击确认'
}

/** 从 Axios 或普通异常中提取可读的后端错误提示 */
function extractErrorMessage(err: unknown, fallback: string): string {
  const backendMsg = (err as { response?: { data?: { message?: string } } })?.response?.data?.message
  if (backendMsg && typeof backendMsg === 'string') {
    return backendMsg
  }
  return err instanceof Error && err.message ? err.message : fallback
}

/** 销毁当前 Tianai 实例，防止事件监听泄漏 */
function destroyTac() {
  if (tacInstance) {
    try {
      tacInstance.destroyWindow()
    } catch {
      // 忽略销毁时可能出现的 DOM 已卸载异常
    }
    tacInstance = null
  }
}

/** 初始化并挂载 Tianai 行为验证码组件 */
async function mountTac() {
  await nextTick()
  destroyTac()
  const host = document.getElementById('vibeboot-tac-container')
  if (host) {
    host.innerHTML = ''
  }
  statusText.value = ''
  isError.value = false
  currentType.value = ''

  const w = window as TacWindow
  if (typeof w.CaptchaConfig !== 'function' || typeof w.TAC !== 'function') {
    statusText.value = '行为验证码组件未加载，请刷新页面重试'
    isError.value = true
    return
  }

  const config = new w.CaptchaConfig({
    bindEl: '#vibeboot-tac-container',
    requestCaptchaDataUrl: '/api/auth/captcha/generate',
    validCaptchaUrl: '/api/auth/captcha/verify',
    validSuccess(response) {
      const token = response?.data?.token
      if (!token) {
        statusText.value = '验证凭证获取失败，请刷新重试'
        isError.value = true
        return
      }
      statusText.value = '验证通过，正在登录...'
      isError.value = false
      visible.value = false
      emit('verified', token)
    },
    validFail() {
      statusText.value =
        currentType.value === 'WORD_IMAGE_CLICK'
          ? '文字点击顺序或位置不正确，请重新尝试'
          : '拼图位置未对齐，请重新尝试'
      isError.value = true
      tacInstance?.reloadCaptcha()
    },
    btnRefreshFun() {
      reloadCaptcha()
    },
    btnCloseFun() {
      visible.value = false
      emit('cancel')
    }
  })

  // 桥接 TAC 请求生命周期到项目统一的 authApi
  config.doSendRequest = async (params: TacSendParams) => {
    const isGenerate = params.url.includes('/generate')
    if (isGenerate) {
      statusText.value = '正在加载安全校验图...'
      isError.value = false
      try {
        const challenge: ImageCaptchaChallenge = await authApi.generateCaptcha()
        currentChallengeId = challenge.id
        currentType.value = challenge.type
        tipText.value = typeTips[challenge.type] || '请按图片提示完成安全验证'
        statusText.value = ''
        return { code: 200, msg: 'OK', data: challenge }
      } catch (err: unknown) {
        const msg = extractErrorMessage(err, '验证码加载失败')
        statusText.value = msg
        isError.value = true
        return { code: 500, msg }
      }
    }

    statusText.value = '正在校验轨迹...'
    isError.value = false
    try {
      const id = params.data?.id || currentChallengeId
      const result = await authApi.verifyCaptcha(id, params.data?.data)
      return { code: 200, msg: 'OK', data: result }
    } catch (err: unknown) {
      const msg = extractErrorMessage(err, '图像验证未通过，请重试')
      statusText.value = msg
      isError.value = true
      return { code: 4001, msg }
    }
  }

  tacInstance = new w.TAC(config, {
    logoUrl: null,
    moveTrackMaskBgColor: 'rgba(30, 159, 255, 0.18)',
    moveTrackMaskBorderColor: '#1e9fff'
  })
  tacInstance.init()
}

/** 刷新一张新的行为验证码 */
function reloadCaptcha() {
  statusText.value = ''
  isError.value = false
  tacInstance?.reloadCaptcha()
}

/** 弹窗完全关闭后清理实例 */
function handleClosed() {
  currentType.value = ''
  destroyTac()
}

onBeforeUnmount(destroyTac)
</script>

<style>
.vb-captcha-dialog {
  border-radius: 14px !important;
  overflow: hidden;
}

.vb-captcha-dialog .el-dialog__header {
  padding: 20px 24px 12px;
  margin-right: 0;
}

.vb-captcha-dialog .el-dialog__headerbtn {
  top: 16px;
  right: 16px;
}

.vb-captcha-dialog .el-dialog__body {
  padding: 4px 28px 12px;
}

.vb-captcha-dialog .el-dialog__footer {
  padding: 0 24px 18px;
}
</style>

<style scoped>
.captcha-header {
  display: flex;
  align-items: center;
  gap: 11px;
}

.captcha-shield {
  flex-shrink: 0;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 36px;
  height: 36px;
  border-radius: 10px;
  background: #eff6ff;
  color: #1e9fff;
  font-size: 18px;
}

.captcha-title {
  font-size: 15.5px;
  font-weight: 600;
  color: #0f172a;
  line-height: 1.3;
}

.captcha-desc {
  font-size: 12px;
  color: #64748b;
  margin-top: 2px;
  line-height: 1.4;
}

.captcha-stage {
  display: flex;
  flex-direction: column;
  align-items: center;
  min-height: 236px;
}

.tac-host {
  width: 300px;
  min-height: 236px;
}

/* 保留 Tianai TAC 1.5.5 内部 300×180 判定坐标，重塑外层容器与滑轨视觉 */
.tac-host :deep(#tianai-captcha-parent) {
  width: 300px;
  height: 236px;
  padding: 0;
  border: 0;
  border-radius: 0;
  box-shadow: none;
  background: transparent;
}

.tac-host :deep(#tianai-captcha-parent #tianai-captcha-box),
.tac-host :deep(#tianai-captcha) {
  width: 300px;
  height: 236px;
}

.tac-host :deep(#tianai-captcha-parent .slider-bottom),
.tac-host :deep(#tianai-captcha .slider-tip) {
  display: none !important;
}

.tac-host :deep(#tianai-captcha .content) {
  width: 300px;
  height: 180px;
  border-radius: 10px;
  overflow: hidden;
  background: #f1f5f9;
  box-shadow: 0 2px 10px rgba(15, 23, 42, 0.08);
}

.tac-host :deep(#tianai-captcha .bg-img-div img) {
  border-radius: 10px;
}

.tac-host :deep(#tianai-captcha .content .tianai-captcha-tips) {
  font-size: 12.5px;
  font-weight: 500;
}

.tac-host :deep(#tianai-captcha .content .tianai-captcha-tips.tianai-captcha-tips-success) {
  background-color: #16b777;
}

.tac-host :deep(#tianai-captcha .content .tianai-captcha-tips.tianai-captcha-tips-error) {
  background-color: #ef4444;
}

.tac-host :deep(#tianai-captcha-parent #tianai-captcha-box .loading) {
  background: linear-gradient(#1e9fff 0 0) 0/0% no-repeat #e2e8f0;
  margin: 108px auto;
}

.tac-host :deep(#tianai-captcha .slider-move) {
  height: 40px;
  margin: 14px 0 0;
  opacity: 1;
  filter: none;
}

.tac-host :deep(#tianai-captcha .slider-move-track) {
  position: relative;
  height: 38px;
  line-height: 38px;
  border-radius: 9px;
  background: #f1f5f9;
  border: 1px solid #e2e8f0;
  color: #94a3b8;
  font-size: 12.5px;
  box-sizing: border-box;
}

.tac-host :deep(#tianai-captcha .slider-move-track::before) {
  content: '向右拖动滑块完成验证';
  font-size: 12.5px;
  color: #94a3b8;
  letter-spacing: 0.3px;
  pointer-events: none;
}

.tac-host :deep(#tianai-captcha #tianai-captcha-slider-move-track-mask) {
  height: 38px;
  top: -1px;
  left: -1px;
  border-radius: 9px;
  background: linear-gradient(90deg, rgba(30, 159, 255, 0.14), rgba(30, 159, 255, 0.28));
  border: 1px solid #1e9fff;
  opacity: 1;
  box-sizing: border-box;
}

.tac-host :deep(#tianai-captcha .slider-move .slider-move-btn) {
  top: -1px;
  width: 58px;
  height: 40px;
  border-radius: 9px;
  background-color: #ffffff;
  border: 1px solid #cbd5e1;
  box-shadow: 0 2px 8px rgba(15, 23, 42, 0.1);
  box-sizing: border-box;
  background-image: url("data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' width='22' height='22' viewBox='0 0 24 24' fill='none' stroke='%231e9fff' stroke-width='2' stroke-linecap='round' stroke-linejoin='round'%3E%3Cpath d='m7 7 5 5-5 5M13 7l5 5-5 5'/%3E%3C/svg%3E") !important;
  background-size: 20px 20px;
  background-position: center;
  background-repeat: no-repeat;
  transition: border-color 0.15s ease, box-shadow 0.15s ease;
}

.tac-host :deep(#tianai-captcha .slider-move .slider-move-btn:hover) {
  border-color: #1e9fff;
  box-shadow: 0 4px 12px rgba(30, 159, 255, 0.24);
}

/* 文字点选（WORD_IMAGE_CLICK）布局与主题适配 */
.captcha-stage[data-type='WORD_IMAGE_CLICK'],
.captcha-stage[data-type='WORD_IMAGE_CLICK'] .tac-host,
.captcha-stage[data-type='WORD_IMAGE_CLICK'] .tac-host :deep(#tianai-captcha-parent),
.captcha-stage[data-type='WORD_IMAGE_CLICK'] .tac-host :deep(#tianai-captcha-parent #tianai-captcha-box),
.captcha-stage[data-type='WORD_IMAGE_CLICK'] .tac-host :deep(#tianai-captcha) {
  height: 280px;
  min-height: 280px;
}

.tac-host :deep(#tianai-captcha .click-tip) {
  display: flex;
  align-items: center;
  justify-content: space-between;
  height: 40px;
  margin-bottom: 8px;
  padding: 0 10px;
  border-radius: 8px;
  background: #f8fafc;
  border: 1px solid #e2e8f0;
  box-sizing: border-box;
}

.tac-host :deep(#tianai-captcha .click-tip #tianai-captcha-click-track-font) {
  position: static;
  height: auto;
  line-height: 20px;
  font-size: 12.5px !important;
  color: #475569;
  font-weight: 500;
}

.tac-host :deep(#tianai-captcha .click-tip .tip-img) {
  position: static;
  height: 32px;
  max-width: 175px;
  object-fit: contain;
}

.tac-host :deep(#tianai-captcha .content #bg-img-click-mask .click-span) {
  background-color: #1e9fff;
  width: 22px;
  height: 22px;
  line-height: 22px;
  font-size: 12px;
  font-weight: 600;
  border: 2px solid #ffffff;
  box-shadow: 0 2px 6px rgba(30, 159, 255, 0.35);
}

.tac-host :deep(#tianai-captcha .click-confirm-btn) {
  height: 38px;
  line-height: 38px;
  margin-top: 12px;
  border-radius: 8px;
  background: #1e9fff;
  background-image: none;
  font-size: 13.5px;
  font-weight: 600;
  letter-spacing: 0.5px;
  color: #ffffff;
  transition: background-color 0.15s ease;
}

.tac-host :deep(#tianai-captcha .click-confirm-btn:hover) {
  background: #0d8ee8;
}

.captcha-status {
  margin-top: 10px;
  font-size: 12px;
  color: #1e9fff;
  min-height: 18px;
}

.captcha-status.is-error {
  color: #ef4444;
}

.captcha-footer {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding-top: 12px;
  border-top: 1px solid #f1f5f9;
}

.captcha-footnote {
  font-size: 12px;
  color: #94a3b8;
}
</style>
