import { ElMessageBox } from "element-plus";

export async function confirmAction(opts: { title: string; message: string; confirmText?: string }): Promise<boolean> {
  try {
    await ElMessageBox.confirm(opts.message, opts.title, {
      confirmButtonText: opts.confirmText || "确定",
      cancelButtonText: "取消",
      type: "warning"
    });
    return true;
  } catch { return false; }
}
