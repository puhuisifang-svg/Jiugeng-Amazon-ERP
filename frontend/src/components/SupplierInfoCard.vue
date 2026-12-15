<script setup lang="ts">
import {computed} from 'vue'
import type {SupplierDto} from '@/api/domain'
import SupplierImage from '@/components/SupplierImage.vue'
import SupplierContactValue from '@/components/SupplierContactValue.vue'
import RowMoreActions from '@/components/RowMoreActions.vue'

const props=defineProps<{supplier:SupplierDto;selected:boolean;writable:boolean;deletable:boolean;disabled:boolean}>()
const emit=defineEmits<{select:[SupplierDto];detail:[SupplierDto];edit:[SupplierDto];copy:[SupplierDto];status:[SupplierDto];delete:[SupplierDto]}>()
const initial=computed(()=>Array.from(props.supplier.name.trim())[0]??'供')
</script>

<template>
  <article
    class="supplier-info-card"
    :class="{'is-selected':selected}"
    :aria-label="supplier.name"
  >
    <header class="supplier-card-heading">
      <SupplierImage
        v-if="supplier.qrImageId||supplier.qrImageUrl"
        :name="supplier.name"
        :image-asset-id="supplier.qrImageId"
        :image-url="supplier.qrImageUrl"
      />
      <span
        v-else
        class="supplier-card-avatar"
        aria-hidden="true"
      >{{ initial }}</span>
      <div class="supplier-card-identity">
        <h2>
          <button
            type="button"
            class="supplier-card-name"
            @click="emit('detail',supplier)"
          >
            {{ supplier.name }}
          </button>
        </h2>
        <div class="supplier-card-badges">
          <span class="supplier-card-category">{{ supplier.categories?.map(c=>c==='PRODUCT'?'产品':'辅料').join(' · ')||'待分类' }}</span>
          <span
            class="supplier-status"
            :class="{'is-disabled':supplier.status==='DISABLED'}"
          >{{ supplier.status==='ACTIVE'?'启用':'停用' }}</span>
        </div>
      </div>
      <input
        type="checkbox"
        :aria-label="`选择${supplier.name}`"
        :checked="selected"
        @change="emit('select',supplier)"
      >
    </header>
    <p
      v-if="supplier.remark"
      class="supplier-card-note"
    >
      备注：{{ supplier.remark }}
    </p>
    <dl class="supplier-card-contacts">
      <div><dt>联系人</dt><dd>{{ supplier.contactPerson||'—' }}</dd></div>
      <div>
        <dt>电话</dt><dd>
          <SupplierContactValue
            :value="supplier.phone"
            phone
          />
        </dd>
      </div>
      <div><dt>微信</dt><dd><SupplierContactValue :value="supplier.wechatId" /></dd></div>
      <div>
        <dt>采购来源</dt><dd>
          <a
            v-if="supplier.sourceUrl"
            :href="supplier.sourceUrl"
            target="_blank"
            rel="noopener noreferrer"
          >1688 采购来源 ↗</a><span v-else>—</span>
        </dd>
      </div>
    </dl>
    <footer class="supplier-card-actions">
      <button
        type="button"
        class="supplier-card-detail"
        @click="emit('detail',supplier)"
      >
        查看详情
      </button>
      <div v-if="writable||deletable">
        <button
          v-if="writable"
          type="button"
          class="supplier-card-edit"
          :disabled="disabled"
          @click="emit('edit',supplier)"
        >
          编辑
        </button>
        <RowMoreActions :label="`${supplier.name}更多操作`">
          <button
            v-if="writable"
            type="button"
            :disabled="disabled"
            @click="emit('copy',supplier)"
          >
            复制
          </button>
          <button
            v-if="writable"
            type="button"
            :disabled="disabled"
            @click="emit('status',supplier)"
          >
            {{ supplier.status==='ACTIVE'?'停用':'启用' }}
          </button>
          <button
            v-if="deletable"
            type="button"
            class="supplier-danger"
            :disabled="disabled"
            @click="emit('delete',supplier)"
          >
            删除
          </button>
        </RowMoreActions>
      </div>
    </footer>
  </article>
</template>

<style scoped>
.supplier-info-card{display:flex;flex-direction:column;min-width:0;padding:16px;background:var(--surface,#fff);border:1px solid var(--line);border-radius:8px;color:var(--ink);font-size:13px;box-sizing:border-box}
.supplier-info-card.is-selected{border-color:#91b8ed;background:#f7faff}
.supplier-card-heading{display:flex;align-items:flex-start;gap:12px}.supplier-card-heading>input{margin:4px 0 0 auto;accent-color:#2864c5}
.supplier-card-avatar{display:grid;place-items:center;flex:none;width:48px;height:48px;background:#edf3fc;color:#38649b;border-radius:8px;font-size:18px;font-weight:600}
.supplier-card-heading :deep(.supplier-thumb){width:48px;height:48px}
.supplier-card-identity{min-width:0;flex:1}.supplier-card-identity h2{margin:0;font-size:15px;line-height:1.6;font-weight:600}
#app .supplier-info-card .supplier-card-name{display:block;max-width:100%;min-height:24px;padding:0;border:0;background:transparent;color:var(--ink);font:inherit;text-align:left;overflow-wrap:anywhere;cursor:pointer}
#app .supplier-info-card .supplier-card-name:hover{color:#2864c5}
.supplier-card-badges{display:flex;gap:6px;flex-wrap:wrap;align-items:center;margin-top:6px;font-size:12px}
.supplier-card-category{padding:2px 6px;border-radius:4px;background:#f2f4f7;color:#64748b}
.supplier-card-note{color:#2864c5;line-height:1.7;white-space:pre-wrap;overflow-wrap:anywhere;margin:12px 0 0}
.supplier-card-contacts{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:12px 16px;margin:18px 0 16px}
.supplier-card-contacts>div{min-width:0}.supplier-card-contacts dt{color:var(--muted);font-size:12px;line-height:1.6;margin-bottom:4px}
.supplier-card-contacts dd{margin:0;line-height:1.7;overflow-wrap:anywhere}.supplier-card-contacts a{color:#2864c5;text-decoration:none}.supplier-card-contacts a:hover{text-decoration:underline}
.supplier-card-contacts :deep(.supplier-contact-value){max-width:100%}.supplier-card-contacts :deep(.supplier-contact-value>a),.supplier-card-contacts :deep(.supplier-contact-value>span){min-width:0}
.supplier-card-actions{display:flex;align-items:center;justify-content:space-between;flex-wrap:wrap;gap:8px;margin-top:auto;padding-top:12px;border-top:1px solid var(--line)}
.supplier-card-actions>div{display:flex;align-items:center;gap:8px;margin-left:auto}
#app .supplier-info-card .supplier-card-detail{min-height:var(--ui-control-height,32px);padding:4px 0;border:0;background:transparent;color:#2864c5;font:inherit;cursor:pointer}
#app .supplier-info-card .supplier-card-edit{min-height:var(--ui-control-height,32px);padding:4px 12px;border:1px solid #d7e2f2;border-radius:4px;background:#fff;color:#2864c5;font:inherit;cursor:pointer}
.supplier-info-card :deep(.row-more-actions__trigger){display:inline-flex;align-items:center;justify-content:center;width:32px;min-height:var(--ui-control-height,32px);border:1px solid #d7e2f2;border-radius:4px;background:#fff;color:#64748b;font-size:20px;line-height:1;cursor:pointer}
.supplier-info-card :deep(.row-more-actions__trigger:hover){background:#f4f7fb;color:#2864c5}
.supplier-info-card :is(a,button,input):focus-visible{outline:2px solid #a6bad3;outline-offset:2px}
</style>
