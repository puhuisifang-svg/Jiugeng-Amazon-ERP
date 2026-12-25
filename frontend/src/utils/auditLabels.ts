import { factoryActions } from './factoryPresentation'
const categories: Record<string, string> = { SECURITY: '登录安全', ACCOUNT: '账号管理', BUSINESS: '业务操作', CONFIG: '系统配置' }
const resources: Record<string, string> = { FORWARDER_DOCUMENT:'货代单据', FACTORY_EXPENSES:'工厂其他开销', FACTORY_EMPLOYEES:'工厂员工', FACTORY_RATES:'工厂工价', FACTORY_REPORTS:'工厂报工', FACTORY_PAYROLL:'工厂工资',
  OALUR_ERP_QUOTA: '鸥鹭额度设置',
  OALUR_SYNC: '鸥鹭 API 同步',
  ROLE: '角色', ACCOUNT: '账号', SECURITY_SETTING: '安全设置', CUSTOMS_WAREHOUSE: 'FBA仓库地址', CUSTOMS_SHIPPER: '报关发货人', CUSTOMS_DOCUMENT: '报关单据', PRODUCT: '产品', PRODUCT_VARIANT: '产品 SKU', MATERIAL: '辅料', AUXILIARY_MATERIAL: '辅料', INVENTORY: '辅料库存', SELECTION: '候选评估', SELECTION_CANDIDATE: '候选产品', WATCH: '店铺监控', IMPORT: '数据导入', PRODUCT_COST: '产品成本', CUSTOMER: '客户', CUSTOMER_PRODUCT: '客户产品', CUSTOMER_ORDER: '客户订单', INVOICE: '发票', CUSTOMER_INVOICE: '客户发票', PURCHASE: '采购单', SUPPLIER: '供应商', SAMPLE_LOCATION: '样品库位', FINANCE: '财务账单', PRODUCT_DEVELOPMENT: '新品开发', PENDING_SHIPMENT: '待发货计划', TODAY_SHIPMENT: '今日发货', PENDING_PRODUCT: '样品待开发', CARTON_LABEL: '外箱标', CATALOG_IMAGE: '产品图片', DASHBOARD_IMAGE: '工作台图片', PRODUCT_MONITOR: '产品监控', WATCH_STORE: '店铺监控', WATCH_PRODUCT: '监控产品',
}
const actions: Record<string, string> = {
  OALUR_QUOTA_UPDATE: '调整九更ERP额度',
  OALUR_KEY_INIT: '初始化鸥鹭密钥',
  OALUR_BIND: '验证鸥鹭授权',
  OALUR_SETTINGS: '修改鸥鹭同步计划',
  OALUR_SYNC: '手动同步鸥鹭',
  FINANCE_ACCOUNT_REMEMBER: '保存收支账户历史',
  PURCHASE_ORDER_DELETE: '删除采购单',
  CUSTOMER_PRODUCT_LABEL_UPLOAD: '上传客户商品标签',
  FORWARDER_DOCUMENT_SAVE:'保存货代单据', AUTHORIZATION_CHANGE_FAILED: '授权变更失败', ROLE_CREATE: '创建角色', ROLE_COPY: '复制角色', ROLE_UPDATE: '修改角色权限', ROLE_DELETE: '删除角色', USER_ROLES_CHANGE: '分配用户角色', ACCOUNT_PROFILE_UPDATE: '修改用户资料', LOGIN: '登录', LOGIN_FAILED: '登录失败', LOGOUT: '退出登录', PASSWORD_CHANGE: '修改密码', PASSWORD_RESET: '重置密码', PASSWORD_RESET_REQUEST: '申请找回密码', PASSWORD_RESET_CONFIRM: '验证找回密码', RECOVERY_CONTACT_CHANGE: '修改找回密码联系方式', ROLE_CHANGE: '修改角色', USER_DEFAULT_PASSWORD_UPDATE: '修改默认初始密码', SESSION_POLICY_UPDATE: '修改登录安全策略', ACCOUNT_CREATE: '创建账号', ACCOUNT_DELETE: '删除账号', ACCOUNT_DISABLE: '停用账号', ACCOUNT_ENABLE: '启用账号', ACCOUNT_LOCK: '锁定账号', ACCOUNT_UNLOCK: '解锁账号',
  PRODUCT_NAME_STYLE_UPDATE: '修改产品名称样式', PRODUCT_SKU_DELETE: '删除产品 SKU', MATERIAL_SUPPLIERS_REPLACE: '调整辅料供应商', CUSTOMER_INTERNAL_INITIALIZE: '初始化内部客户', CARTON_TEMPLATE_SAVE: '保存外箱标模板', CARTON_LABEL_EXPORT: '导出外箱标', CATALOG_IMAGE_UPLOAD: '上传产品图片', DASHBOARD_IMAGE_UPLOAD: '上传工作台图片', INVENTORY_SAFETY_STOCK_UPDATE: '调整安全库存', INVENTORY_REVERSAL: '冲销库存流水', INVENTORY_INBOUND: '库存入库', INVENTORY_OUTBOUND: '库存出库', SHIPMENT_DISPATCH: '确认发货', CANDIDATE_DELETE: '删除候选', CANDIDATE_TRANSITION: '变更候选评估状态', DEVELOPMENT_IN_PROGRESS: '开始新品开发', DEVELOPMENT_COMPLETED: '完成新品开发', DEVELOPMENT_MANUAL_CREATE: '手动创建开发项目', DEVELOPMENT_DELETE: '删除开发项目', DEVELOPMENT_VOID: '作废开发项目', WATCH_STORE_REMARK: '修改店铺备注', DASHBOARD_TODAY_TRANSFER_PENDING: '转入待发货计划', DASHBOARD_PENDING_SHIPMENT_SPLIT: '部分转入今日发货', DASHBOARD_PENDING_SHIPMENT_TRANSFER: '转入今日发货', DASHBOARD_PENDING_SHIPMENT_RETURN: '退回待发货计划', DASHBOARD_TODAY_RECEIVE: '接收发货任务',
}
const objects: Record<string, string> = { CUSTOMS_ATTACHMENT:'报关附件', FORWARDER_DOCUMENT:'货代单据', CUSTOMS_WAREHOUSE: 'FBA仓库地址', CUSTOMS_SHIPPER: '报关发货人', CUSTOMS_DOCUMENT: '报关单据', PRODUCT: '产品', PRODUCT_VARIANT: '产品 SKU', MATERIAL: '辅料', CUSTOMER: '客户', CUSTOMER_PRODUCT: '客户产品', ORDER: '客户订单', ORDER_DOCUMENT: '订单附件', ORDER_LOGISTICS: '订单物流', ORDER_SHIPMENT: '订单发货', INVOICE: '发票', FINANCE_ACCOUNT: '收支账户', FINANCE_SHOP: '账单店铺', FINANCE_BILL: '账单', FINANCE_ATTACHMENT: '账单凭证', PURCHASE_ORDER: '采购单', PURCHASE_RECEIPT: '采购收货', SAMPLE: '样品库位', CANDIDATE: '候选产品', CANDIDATE_EVALUATION: '候选评估', DEVELOPMENT: '开发项目', SUPPLIER: '供应商', WATCH_STORE: '监控店铺', WATCH_PRODUCT: '监控产品', PRODUCT_MONITOR: '监控产品', DASHBOARD_PENDING_SHIPMENT: '待发货计划', DASHBOARD_TODAY: '今日发货', DASHBOARD_PENDING_PRODUCT: '样品待开发', PRODUCT_COST: '产品成本', IMPORT: '导入任务' }
const verbs: Record<string, string> = { CREATE: '创建', UPDATE: '修改', DELETE: '删除', REMOVE: '移除', ENABLE: '启用', DISABLE: '停用', ADD: '添加', ARCHIVE: '归档', SUBMIT: '提交', CANCEL: '取消', VOID: '作废', CONFIRM: '确认', CLOSE: '关闭', COMPLETE: '完成', COPY: '复制', EXPORT: '导出', UPLOAD: '上传', PUBLISH: '发布', ARRANGE: '安排', REVOKE: '撤回', REVERSE: '冲销' }
export const categoryLabel = (code: string) => categories[code] || '其他类别'
export const resourceLabel = (code: string) => resources[code] || '其他资源'
export function actionLabel(code: string) { if(code.startsWith('FACTORY_')&&factoryActions[code.slice(8)]) return factoryActions[code.slice(8)]!; if (actions[code]) return actions[code]; const split = code.lastIndexOf('_'), object = objects[code.slice(0, split)], verb = verbs[code.slice(split + 1)]; return object && verb ? `${verb}${object}` : '其他操作' }
