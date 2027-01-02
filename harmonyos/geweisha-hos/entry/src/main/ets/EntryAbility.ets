import { AbilityConstant, UIAbility, Want } from '@kit.AbilityKit';
import { hilog } from '@kit.PerformanceAnalysisKit';
import { window } from '@kit.ArkUI';
import { BusinessError } from '@kit.BasicServicesKit';
import fs from '@ohos.file.fs';

export default class EntryAbility extends UIAbility {
  onCreate(want: Want, launchParam: AbilityConstant.LaunchParam): void {
    hilog.info(0x0000, 'GeweishaHOS', 'onCreate');
    // 应用私有沙箱根目录（等价 Android Capacitor Directory.DOCUMENTS）
    AppStorage.setOrCreate<string>('gwRoot', this.context.filesDir);
    try {
      fs.mkdirSync(this.context.filesDir + '/noname', true);
    } catch (e) {}
  }

  onWindowStageCreate(windowStage: window.WindowStage): void {
    hilog.info(0x0000, 'GeweishaHOS', 'onWindowStageCreate');
    windowStage.loadContent('pages/Index', (err: BusinessError) => {
      if (err.code) {
        hilog.error(0x0000, 'GeweishaHOS', 'loadContent failed: %{public}d', err.code);
      }
    });
  }

  onForeground(): void {}
  onBackground(): void {}
  onDestroy(): void {
    hilog.info(0x0000, 'GeweishaHOS', 'onDestroy');
  }
}
