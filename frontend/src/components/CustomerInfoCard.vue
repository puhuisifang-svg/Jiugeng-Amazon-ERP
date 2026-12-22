<script setup lang="ts">
import {computed} from 'vue'
import {RouterLink} from 'vue-router'
import {customerAddresses,type Customer} from '@/api/customers'
import RowMoreActions from '@/components/RowMoreActions.vue'

const props=defineProps<{customer:Customer;writable:boolean}>()
const emit=defineEmits<{edit:[Customer];default:[Customer];templates:[Customer];wechat:[string]}>()
const addresses=computed(()=>customerAddresses(props.customer))
const primaryAddress=computed(()=>addresses.value.find(address=>address.defaultAddress)??addresses.value[0])
const otherAddresses=computed(()=>addresses.value.filter(address=>address!==primaryAddress.value))
const initial=computed(()=>Array.from(props.customer.name.trim())[0]??'客')
</script>

<template>
  <article
    class="customer-info-card"
    :aria-label="customer.name"
    :class="{'is-default':customer.defaultCustomer}"
  >
    <header class="customer-card-heading">
      <span
        class="customer-card-avatar"
        aria-hidden="true"
      >{{ initial }}</span>
      <div class="customer-card-identity">
        <h2>{{ customer.name }}</h2>
        <span
          v-if="customer.defaultCustomer"
          class="customer-card-default"
        >默认客户</span>
      </div>
      <span
        class="customer-card-state"
        :data-state="customer.status"
      >{{ customer.status==='ACTIVE'?'启用':'停用' }}</span>
    </header>
    <dl class="customer-card-contacts">
      <div><dt>联系人</dt><dd>{{ customer.contactPerson||'—' }}</dd></div>
      <div>
        <dt>手机号</dt><dd>
          <a
            v-if="customer.phone"
            :href="`tel:${encodeURIComponent(customer.phone)}`"
          >{{ customer.phone }}</a><span v-else>—</span>
        </dd>
      </div>
      <div>
        <dt>微信</dt><dd>
          {{ customer.wechatId||'—' }}<button
            v-if="customer.wechatImageId"
            type="button"
            class="customer-card-wechat"
            @click="emit('wechat',customer.wechatImageId)"
          >
            查看名片
          </button>
        </dd>
      </div>
      <div><dt>1688账号</dt><dd>{{ customer.account1688||'—' }}</dd></div>
    </dl>
    <section class="customer-card-address">
      <h3>
        <svg
          viewBox="0 0 24 24"
          aria-hidden="true"
        >
          <path d="M20 10c0 5-8 12-8 12S4 15 4 10a8 8 0 1 1 16 0Z" /><circle
            cx="12"
            cy="10"
            r="3"
          />
        </svg>
        {{ primaryAddress?.defaultAddress?'默认收货地址':'收货地址' }}
      </h3>
      <template v-if="primaryAddress">
        <p
          v-if="primaryAddress.contactPerson||primaryAddress.phone"
          class="customer-card-recipient"
        >
          <span>{{ primaryAddress.contactPerson }}</span><span>{{ primaryAddress.phone }}</span>
        </p>
        <p>{{ primaryAddress.address||'未填写详细地址' }}</p>
      </template>
      <p
        v-else
        class="customer-card-muted"
      >
        尚未添加收货地址
      </p>
      <details
        v-if="otherAddresses.length"
        class="customer-card-other-addresses"
      >
        <summary>其他 {{ otherAddresses.length }} 个收货地址</summary>
        <div
          v-for="(address,index) in otherAddresses"
          :key="index"
        >
          <p class="customer-card-recipient">
            <span>{{ address.contactPerson }}</span><span>{{ address.phone }}</span>
          </p>
          <p>{{ address.address||'未填写详细地址' }}</p>
        </div>
      </details>
    </section>
    <p
      v-if="customer.remark"
      class="customer-card-note"
    >
      <span>备注</span>{{ customer.remark }}
    </p>
    <footer class="customer-card-actions">
      <RouterLink :to="{path:'/customers/products',query:{customerId:customer.id}}">
        客户商品
        <svg
          viewBox="0 0 24 24"
          aria-hidden="true"
        ><path d="M5 12h14m-6-6 6 6-6 6" /></svg>
      </RouterLink>
      <div v-if="writable">
        <button
          type="button"
          class="customer-card-edit"
          @click="emit('edit',customer)"
        >
          编辑
        </button>
        <RowMoreActions :label="`${customer.name}更多操作`">
          <button
            type="button"
            @click="emit('templates',customer)"
          >
            外箱标模板
          </button>
          <button
            v-if="customer.status==='ACTIVE'&&!customer.defaultCustomer"
            type="button"
            @click="emit('default',customer)"
          >
            设为默认
          </button>
        </RowMoreActions>
      </div>
    </footer>
  </article>
</template>

<style scoped>
.customer-info-card {
  display:flex; flex-direction:column; min-width:0; box-sizing:border-box;
  padding:16px 16px 12px; background:var(--surface,#fff); border:1px solid var(--line);
  border-radius:8px; color:var(--ink); font-size:13px; line-height:1.55;
}
.customer-info-card.is-default { border-color:#afd4bf; }
.customer-card-heading, .customer-card-identity, .customer-card-state { display:flex; align-items:center; gap:10px; }
.customer-card-avatar {
  display:grid; place-items:center; flex:none; width:34px; height:34px;
  background:#edf3fc; color:#315e99; border-radius:8px; font-size:16px; font-weight:600;
}
.is-default .customer-card-avatar { background:#e9f6ee; color:#22764e; }
.customer-card-identity { flex:1; min-width:0; flex-wrap:wrap; gap:4px 8px; }
.customer-card-identity h2 { margin:0; font-size:15px; line-height:1.5; overflow-wrap:anywhere; font-weight:600; }
.customer-card-default { padding:1px 6px; border:1px solid #cbe9d9; border-radius:4px; background:#f1faf5; color:#20734c; font-size:12px; }
.customer-card-state { gap:5px; font-size:12px; flex:none; color:#23744f; }
.customer-card-state::before { content:""; width:6px; height:6px; background:currentColor; border-radius:50%; }
.customer-card-state[data-state=DISABLED] { color:var(--muted); }
.customer-card-contacts { display:grid; grid-template-columns:minmax(0,1fr) minmax(0,1fr); gap:10px 16px; margin:14px 0; }
.customer-card-contacts dt { color:var(--muted); font-size:12px; margin-bottom:2px; }
.customer-card-contacts dd { margin:0; overflow-wrap:anywhere; font-variant-numeric:tabular-nums; }
.customer-card-contacts a, .customer-card-actions>a { color:#2864c5; text-decoration:none; }
.customer-card-contacts a:hover, .customer-card-actions>a:hover { text-decoration:underline; }
.customer-card-address { padding:10px 12px; border-radius:6px; background:#f5f8fc; }
.customer-card-address h3 { display:flex; align-items:center; gap:5px; margin:0 0 5px; color:#5a6c83; font-size:12px; font-weight:500; }
.customer-card-address p { margin:0; white-space:pre-wrap; overflow-wrap:anywhere; }
.customer-card-address .customer-card-recipient { display:flex; flex-wrap:wrap; gap:0 12px; margin-bottom:2px; font-weight:500; }
.customer-card-recipient span { min-width:0; }
.customer-card-muted { color:var(--muted); }
.customer-card-other-addresses summary { width:fit-content; margin-top:4px; color:#2864c5; line-height:26px; font-size:12px; cursor:pointer; }
.customer-card-other-addresses>div { border-top:1px solid #dce5ef; padding-top:8px; margin-top:6px; }
.customer-card-note { display:flex; gap:10px; color:#2864c5; line-height:1.65; white-space:pre-wrap; overflow-wrap:anywhere; margin:10px 0 0; }
.customer-card-note>span { flex:none; color:var(--muted); font-size:12px; line-height:22px; }
.customer-card-actions { display:flex; align-items:center; justify-content:space-between; flex-wrap:wrap; gap:8px; margin-top:auto; padding-top:12px; }
.customer-card-actions>div { display:flex; gap:8px; align-items:center; margin-left:auto; }
.customer-card-actions>a { display:inline-flex; gap:5px; align-items:center; min-height:32px; font-weight:500; }
.customer-card-actions svg, .customer-card-address svg { width:15px; height:15px; fill:none; stroke:currentColor; stroke-width:1.8; stroke-linecap:round; stroke-linejoin:round; }
#app .customer-info-card .customer-card-edit, .customer-info-card :deep(.row-more-actions__trigger) {
  display:inline-flex; align-items:center; justify-content:center; min-height:32px; border:1px solid #d7e2f2;
  border-radius:5px; background:white; color:#2864c5; font:inherit; padding:4px 14px; cursor:pointer;
}
.customer-info-card :deep(.row-more-actions__trigger) { width:32px; padding:0; color:#64748b; font-size:20px; line-height:1; }
#app .customer-info-card .customer-card-wechat { min-height:24px; margin-left:6px; border:0; background:transparent; color:#2864c5; padding:0; font-size:12px; cursor:pointer; }
#app .customer-info-card .customer-card-edit:hover, .customer-info-card :deep(.row-more-actions__trigger:hover) { background:#f4f7fb; color:#2864c5; }
.customer-info-card :is(a,button,summary):focus-visible { outline:2px solid #a6bad3; outline-offset:2px; }
</style>
