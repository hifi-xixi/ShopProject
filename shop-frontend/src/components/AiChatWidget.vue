<template>
  <div class="ai-chat">
    <!-- 对话面板 -->
    <transition name="pop">
      <div v-if="open" class="panel">
        <div class="panel-head">
          <div class="head-left">
            <span class="dot"></span>
            <b>智能客服</b>
          </div>
          <div class="head-right">
            <a class="head-btn" @click="clearChat">清空</a>
            <a class="head-btn" @click="open = false">✕</a>
          </div>
        </div>

        <div ref="body" class="panel-body">
          <!-- 未登录：客服要按用户隔离订单，必须先登录 -->
          <div v-if="!store.isLoggedIn" class="need-login">
            <p>登录后即可咨询商品、库存和订单问题</p>
            <button class="btn primary" @click="goLogin">去登录</button>
          </div>

          <template v-else>
            <div v-for="(m, i) in messages" :key="i" class="msg" :class="m.role">
              <div class="avatar">{{ m.role === 'user' ? '我' : '🤖' }}</div>
              <div class="bubble">
                <span v-if="m.role === 'assistant' && m.pending && !m.text" class="typing">
                  <i></i><i></i><i></i>
                </span>
                <span v-else class="text">{{ m.text }}</span>
              </div>
            </div>

            <!-- 首屏引导问法，降低使用门槛 -->
            <div v-if="messages.length === 0" class="chips">
              <span v-for="q in quickQuestions" :key="q" class="chip" @click="send(q)">{{ q }}</span>
            </div>
          </template>
        </div>

        <div v-if="store.isLoggedIn" class="panel-foot">
          <input
            v-model="input"
            class="chat-input"
            :placeholder="streaming ? '客服正在回复…' : '想问点什么？'"
            :disabled="streaming"
            maxlength="500"
            @keyup.enter="send()"
          />
          <button class="btn primary" :disabled="streaming || !input.trim()" @click="send()">
            {{ streaming ? '回复中' : '发送' }}
          </button>
        </div>
      </div>
    </transition>

    <!-- 悬浮入口 -->
    <button class="chat-float" :class="{ active: open }" title="智能客服" @click="toggle">
      {{ open ? '✕' : '💬' }}
    </button>
  </div>
</template>

<script>
import store from '../store'
import { productHttp, errMsg } from '../utils/request'
import { PRODUCT_BASE_URL } from '../utils/config'

const CONVERSATION_KEY = 'ecommerce_ai_conversation'

/**
 * 智能客服悬浮窗
 *
 * 优先用 SSE 流式接口 /product/ai/chat/stream，回答逐字显示；
 * 流式接不上（被代理截断、浏览器不支持等）时自动退回一次性接口 /product/ai/chat。
 *
 * 为什么不用 EventSource：EventSource 不能自定义请求头，
 * 而登录态是放在 Authorization 头里的（见 utils/request.js），所以只能用 fetch 读流。
 */
export default {
  name: 'AiChatWidget',
  data () {
    return {
      store,
      open: false,
      input: '',
      streaming: false,
      messages: [],
      conversationId: localStorage.getItem(CONVERSATION_KEY) || '',
      // 读流用的取消句柄，关闭面板/组件销毁时要中断，避免连接泄漏
      controller: null,
      quickQuestions: [
        '有什么值得买的耳机？',
        '我最近的订单到哪了？',
        '怎么用优惠券？'
      ]
    }
  },
  beforeDestroy () {
    this.abort()
  },
  methods: {
    toggle () {
      this.open = !this.open
      if (this.open) {
        this.$nextTick(this.scrollToBottom)
      } else {
        this.abort()
      }
    },
    goLogin () {
      this.open = false
      this.$router.push({ path: '/login', query: { redirect: this.$route.fullPath } })
    },
    clearChat () {
      this.messages = []
      localStorage.removeItem(CONVERSATION_KEY)
      this.conversationId = ''
    },
    /** 只中断底层连接（不动 streaming 状态），用于流式失败后回落前先收尾 */
    closeStream () {
      if (this.controller) {
        try { this.controller.abort() } catch (e) { /* 忽略 */ }
        this.controller = null
      }
    },
    abort () {
      this.closeStream()
      this.streaming = false
    },
    scrollToBottom () {
      const el = this.$refs.body
      if (el) el.scrollTop = el.scrollHeight
    },
    async send (preset) {
      const text = (preset || this.input || '').trim()
      if (!text || this.streaming) return
      if (!store.isLoggedIn) {
        this.goLogin()
        return
      }

      this.input = ''
      this.messages.push({ role: 'user', text })
      const reply = { role: 'assistant', text: '', pending: true }
      this.messages.push(reply)
      this.streaming = true
      this.$nextTick(this.scrollToBottom)

      try {
        await this.streamReply(text, reply)
      } catch (e) {
        // 先收掉可能还挂着的流（例如后端返回 406/报错时 reader 仍是打开的）
        this.closeStream()
        // 流式失败 → 退回一次性接口，保证用户始终能拿到回答
        try {
          await this.syncReply(text, reply)
        } catch (e2) {
          reply.text = errMsg(e2, '客服暂时不可用，请稍后再试')
        }
      } finally {
        reply.pending = false
        this.streaming = false
        this.controller = null
        this.$nextTick(this.scrollToBottom)
      }
    },

    /**
     * 流式回答：自己解析 SSE 报文
     */
    async streamReply (text, reply) {
      this.controller = typeof AbortController !== 'undefined' ? new AbortController() : null
      const res = await fetch(PRODUCT_BASE_URL + '/product/ai/chat/stream', {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json',
          ...(store.accessToken ? { Authorization: 'Bearer ' + store.accessToken } : {})
        },
        body: JSON.stringify({ message: text, conversationId: this.conversationId || undefined }),
        signal: this.controller ? this.controller.signal : undefined
      })

      // 校验失败 / 未登录时后端返回的是 JSON（不是事件流），这里要把 msg 取出来给用户看
      const ctype = res.headers.get('content-type') || ''
      if (!res.ok || !ctype.includes('text/event-stream')) {
        const body = await res.json().catch(() => null)
        throw new Error((body && (body.msg || body.message)) || `请求失败(${res.status})`)
      }

      const reader = res.body.getReader()
      const decoder = new TextDecoder('utf-8')
      let buffer = ''
      let gotAny = false

      while (true) {
        const { done, value } = await reader.read()
        if (done) break
        buffer += decoder.decode(value, { stream: true })

        // SSE 以「空行」为一条消息的结束
        let sep
        while ((sep = buffer.indexOf('\n\n')) >= 0) {
          const raw = buffer.slice(0, sep)
          buffer = buffer.slice(sep + 2)
          const evt = parseSseEvent(raw)
          if (!evt) continue
          if (evt.event === 'conversationId') {
            this.conversationId = evt.data
            localStorage.setItem(CONVERSATION_KEY, evt.data)
          } else if (evt.event === 'message') {
            gotAny = true
            reply.text += evt.data
            this.scrollToBottom()
          } else if (evt.event === 'error') {
            throw new Error(evt.data)
          }
        }
      }

      if (!gotAny && !reply.text) {
        // 一个 token 都没收到，多半是流被中断，交给上层走兜底
        throw new Error('stream empty')
      }
    },

    /**
     * 兜底：一次性接口
     */
    async syncReply (text, reply) {
      const res = await productHttp.post('/product/ai/chat', {
        message: text,
        conversationId: this.conversationId || undefined
      })
      const data = res.data || {}
      if (data.conversationId) {
        this.conversationId = data.conversationId
        localStorage.setItem(CONVERSATION_KEY, data.conversationId)
      }
      reply.text = data.reply || '抱歉，我这边没有理解您的问题。'
    }
  }
}

/**
 * 解析单条 SSE 报文 → { event, data }
 *
 * 注意：按 SSE 规范，同一条消息里出现多个 data 行时要用 \n 拼起来。
 * Spring 的 SseEmitter 遇到内容里含换行（模型输出多段文字很常见）就会拆成多行 data，
 * 不拼接的话回答会被截断且段落错乱。
 */
function parseSseEvent (raw) {
  let event = 'message'
  const dataLines = []
  for (const line of raw.split('\n')) {
    if (line.startsWith('event:')) {
      event = line.slice(6).trim()
    } else if (line.startsWith('data:')) {
      dataLines.push(line.slice(5).replace(/^ /, ''))
    }
  }
  if (!dataLines.length) return null
  return { event, data: dataLines.join('\n') }
}
</script>

<style scoped>
/* 悬浮按钮：放在购物车按钮上方，避免和它重叠 */
.chat-float {
  position: fixed;
  right: 26px;
  bottom: 96px;
  width: 54px;
  height: 54px;
  border-radius: 50%;
  background: linear-gradient(135deg, #7b5cff, #a88bff);
  border: none;
  color: #fff;
  font-size: 22px;
  line-height: 1;
  cursor: pointer;
  box-shadow: 0 4px 14px rgba(123, 92, 255, 0.4);
  z-index: 1000;
  display: flex;
  align-items: center;
  justify-content: center;
  transition: transform 0.2s, box-shadow 0.2s;
}
.chat-float:hover { transform: translateY(-2px) scale(1.04); }
.chat-float.active { background: linear-gradient(135deg, #5a3fd6, #7b5cff); }

/* 对话面板 */
.panel {
  position: fixed;
  right: 26px;
  bottom: 162px;
  width: 370px;
  height: 480px;
  background: #fff;
  border-radius: 12px;
  box-shadow: 0 8px 32px rgba(0, 0, 0, 0.16);
  z-index: 1000;
  display: flex;
  flex-direction: column;
  overflow: hidden;
}
.panel-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 12px 14px;
  background: linear-gradient(135deg, #7b5cff, #a88bff);
  color: #fff;
  font-size: 14px;
}
.head-left { display: flex; align-items: center; gap: 7px; }
.dot { width: 7px; height: 7px; border-radius: 50%; background: #6ef7a8; }
.head-btn { color: #fff; font-size: 12px; cursor: pointer; opacity: 0.85; margin-left: 10px; }
.head-btn:hover { opacity: 1; }

.panel-body {
  flex: 1;
  overflow-y: auto;
  padding: 14px;
  background: #f7f8fc;
}
.msg { display: flex; gap: 8px; margin-bottom: 14px; }
.msg.user { flex-direction: row-reverse; }
.avatar {
  flex: none;
  width: 30px;
  height: 30px;
  border-radius: 50%;
  background: #e8ecf7;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 14px;
}
.msg.user .avatar { background: #dfe8ff; }
.bubble {
  max-width: 78%;
  padding: 9px 12px;
  border-radius: 10px;
  background: #fff;
  font-size: 13px;
  line-height: 1.6;
  color: #333;
  word-break: break-word;
  box-shadow: 0 1px 3px rgba(0, 0, 0, 0.05);
}
.msg.user .bubble { background: #7b5cff; color: #fff; }
.text { white-space: pre-wrap; }

/* 「正在输入」三点动画 */
.typing { display: inline-flex; gap: 4px; align-items: center; height: 16px; }
.typing i {
  width: 6px; height: 6px; border-radius: 50%;
  background: #b9c2d8; animation: blink 1.2s infinite;
}
.typing i:nth-child(2) { animation-delay: 0.2s; }
.typing i:nth-child(3) { animation-delay: 0.4s; }
@keyframes blink { 0%, 60%, 100% { opacity: 0.3; } 30% { opacity: 1; } }

.chips { display: flex; flex-wrap: wrap; gap: 8px; margin-top: 4px; }
.chip {
  background: #fff;
  border: 1px solid #e0e5f2;
  color: #5a6b8c;
  font-size: 12px;
  padding: 6px 10px;
  border-radius: 14px;
  cursor: pointer;
  transition: all 0.2s;
}
.chip:hover { border-color: #7b5cff; color: #7b5cff; }

.need-login {
  text-align: center;
  padding: 70px 20px;
  color: #666;
  font-size: 13px;
}
.need-login p { margin-bottom: 14px; }

.panel-foot {
  display: flex;
  gap: 8px;
  padding: 10px;
  border-top: 1px solid #f0f2f5;
  background: #fff;
}
.chat-input {
  flex: 1;
  border: 1px solid #e0e5f2;
  border-radius: 8px;
  padding: 9px 12px;
  font-size: 13px;
  outline: none;
}
.chat-input:focus { border-color: #7b5cff; }
.panel-foot .btn { padding: 0 16px; font-size: 13px; }
.panel-foot .btn.primary { background: #7b5cff; }
.panel-foot .btn.primary:hover { background: #6544e0; }

/* 面板弹出动画 */
.pop-enter-active, .pop-leave-active { transition: opacity 0.2s, transform 0.2s; }
.pop-enter, .pop-leave-to { opacity: 0; transform: translateY(12px) scale(0.97); }
</style>
