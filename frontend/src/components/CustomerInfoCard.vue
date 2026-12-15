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
        <div class="customer-card-badges">
          <span
            v-if="customer.defaultCustomer"
            class="customer-card-default"
          >默认客户</span>
          <span
            class="business-status"
            :data-state="customer.status"
          >{{ customer.status==='ACTIVE'?'启用':'停用' }}</span>
        </div>
      </div>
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
      <h3>{{ primaryAddress?.defaultAddress?'默认收货地址':'收货地址' }}</h3>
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
        客户商品 ↗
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
.customer-info-card{display:flex;flex-direction:column;min-width:0;padding:16px;background:var(--surface,#fff);border:1px solid var(--line);border-radius:8px;color:var(--ink);font-size:13px;box-sizing:border-box}
.customer-info-card.is-default{border-color:#b9d7c7}
.customer-card-heading{display:flex;align-items:flex-start;gap:12px}
.customer-card-avatar{display:grid;place-items:center;flex:none;width:40px;height:40px;background:#edf3fc;color:#38649b;border-radius:8px;font-size:18px;font-weight:600}
.customer-card-identity{min-width:0}.customer-card-identity h2{margin:0;font-size:15px;line-height:1.6;overflow-wrap:anywhere;font-weight:600}
.customer-card-badges{display:flex;gap:6px;flex-wrap:wrap;align-items:center;margin-top:6px}
.customer-card-default{padding:2px 7px;border-radius:4px;background:#edf7f1;color:#21834a;font-size:12px}
.customer-card-contacts{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:14px 16px;margin:20px 0 16px}
.customer-card-contacts>div{min-width:0}.customer-card-contacts dt{color:var(--muted);font-size:12px;line-height:1.6;margin-bottom:4px}
.customer-card-contacts dd{margin:0;line-height:1.6;overflow-wrap:anywhere}
.customer-card-contacts a,.customer-card-actions>a{color:#2864c5;text-decoration:none}.customer-card-contacts a:hover,.customer-card-actions>a:hover{text-decoration:underline}
.customer-card-address{border-top:1px solid var(--line);padding-top:12px;font-size:13px}
.customer-card-address h3{font-size:12px;color:var(--muted);font-weight:400;margin:0 0 6px;line-height:1.6}
.customer-card-address p{margin:0;line-height:1.7;white-space:pre-wrap;overflow-wrap:anywhere}
.customer-card-recipient{display:flex;flex-wrap:wrap;gap:4px 12px}.customer-card-muted{color:var(--muted)}
.customer-card-other-addresses{margin-top:8px}.customer-card-other-addresses summary{width:fit-content;cursor:pointer;color:#2864c5;line-height:28px;font-size:12px}
.customer-card-other-addresses>div{border-left:2px solid #e6ebf2;padding-left:10px;margin-top:10px}
.customer-card-note{color:#2864c5;line-height:1.7;white-space:pre-wrap;overflow-wrap:anywhere;margin:12px 0 0}
.customer-card-note>span{font-size:12px;color:var(--muted);margin-right:8px}
.customer-card-actions{display:flex;align-items:center;justify-content:space-between;flex-wrap:wrap;gap:8px;margin-top:auto;padding-top:16px}
.customer-card-actions>div{display:flex;align-items:center;gap:8px;margin-left:auto}
.customer-card-actions>a{display:inline-flex;align-items:center;min-height:32px}
#app .customer-info-card .customer-card-edit{min-height:32px;border:1px solid #d7e2f2;border-radius:4px;background:#fff;color:#2864c5;font:inherit;padding:4px 12px;cursor:pointer}
#app .customer-info-card .customer-card-wechat{display:block;min-height:24px;border:0;background:transparent;color:#2864c5;padding:2px 0;font-size:12px;cursor:pointer}
.customer-info-card :deep(.row-more-actions__trigger){display:inline-flex;align-items:center;justify-content:center;width:32px;min-height:32px;border:1px solid #d7e2f2;border-radius:4px;background:#fff;color:#64748b;font-size:20px;line-height:1;cursor:pointer}
.customer-info-card :deep(.row-more-actions__trigger:hover){background:#f4f7fb;color:#2864c5}
.customer-info-card :is(a,button,summary):focus-visible{outline:2px solid #a6bad3;outline-offset:2px}
</style>
