package com.limelight.ui.gamemenu;

import android.text.TextUtils;
import android.view.View;
import android.widget.ImageButton;
import android.widget.TextView;

import com.limelight.Game;
import com.limelight.R;
import com.limelight.nvstream.http.HostPlatform;
import com.limelight.ui.BaseFragmentDialog.BaseGameMenuDialog;

/**
 * Description
 * Date: 2024-10-20
 * Time: 16:07
 */
public class GameFunctionFragment extends BaseGameMenuDialog implements View.OnClickListener {
    @Override
    public int getLayoutRes() {
        return R.layout.dialog_game_menu_function;
    }

    private ImageButton ibtn_back;
    private TextView tx_title;

    public static final int ACTION_MAC_SPOTLIGHT = 100;
    public static final int ACTION_MAC_FORCE_QUIT = 101;
    public static final int ACTION_MAC_LOCK_SCREEN = 102;

    private String title;
    private HostPlatform hostPlatform = HostPlatform.UNKNOWN;

    @Override
    public void bindView(View v) {
        super.bindView(v);
        ibtn_back=v.findViewById(R.id.ibtn_back);
        tx_title=v.findViewById(R.id.tx_title);

        if(!TextUtils.isEmpty(title)){
            tx_title.setText(title);
        }
        ibtn_back.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dismiss();
            }
        });
        v.findViewById(R.id.btn_task_manager).setOnClickListener(this);
        v.findViewById(R.id.btn_sleep).setOnClickListener(this);
        v.findViewById(R.id.btn_shutdown).setOnClickListener(this);
        v.findViewById(R.id.btn_clipboard_to_pc).setOnClickListener(view -> syncClipboard(true));
        v.findViewById(R.id.btn_clipboard_from_pc).setOnClickListener(view -> syncClipboard(false));
        v.findViewById(R.id.btn_clipboard_send).setOnClickListener(this);
        v.findViewById(R.id.btn_reboot).setOnClickListener(this);
        v.findViewById(R.id.btn_open_setting).setOnClickListener(this);
        v.findViewById(R.id.btn_logout).setOnClickListener(this);
        v.findViewById(R.id.btn_clipboard_open).setOnClickListener(this);
        v.findViewById(R.id.btn_computer).setOnClickListener(this);
        v.findViewById(R.id.btn_win_center).setOnClickListener(this);
        v.findViewById(R.id.btn_win_p).setOnClickListener(this);
        v.findViewById(R.id.btn_hdr).setOnClickListener(this);

        v.findViewById(R.id.btn_display_1).setOnClickListener(this);
        v.findViewById(R.id.btn_display_2).setOnClickListener(this);
        v.findViewById(R.id.btn_display_3).setOnClickListener(this);
        v.findViewById(R.id.btn_display_4).setOnClickListener(this);

        v.findViewById(R.id.btn_mac_clipboard_send).setOnClickListener(this);
        v.findViewById(R.id.btn_mac_spotlight).setOnClickListener(this);
        v.findViewById(R.id.btn_mac_force_quit).setOnClickListener(this);
        v.findViewById(R.id.btn_mac_lock_screen).setOnClickListener(this);

        boolean macOs = hostPlatform != null && hostPlatform.isMacOs();
        v.findViewById(R.id.row_function_macos).setVisibility(macOs ? View.VISIBLE : View.GONE);
        int windowsVisibility = macOs ? View.GONE : View.VISIBLE;
        v.findViewById(R.id.row_function_displays).setVisibility(windowsVisibility);
        v.findViewById(R.id.row_function_power).setVisibility(windowsVisibility);
        v.findViewById(R.id.row_function_system).setVisibility(windowsVisibility);
        v.findViewById(R.id.row_function_windows).setVisibility(windowsVisibility);
    }

    private void syncClipboard(boolean toPc) {
        if (getActivity() instanceof Game) {
            ((Game) getActivity()).syncClipboard(toPc);
        }
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public void setHostPlatform(HostPlatform hostPlatform) {
        this.hostPlatform = hostPlatform != null ? hostPlatform : HostPlatform.UNKNOWN;
    }

    private onClick click;

    @Override
    public void onClick(View v) {
        if(click==null){
            return;
        }
        if(v.getId()==R.id.btn_logout){
            click.click("注销",0);
            return;
        }
        if(v.getId()==R.id.btn_shutdown){
            click.click("关机",1);
            return;
        }
        if(v.getId()==R.id.btn_sleep){
            click.click("睡眠",2);
            return;
        }
        if(v.getId()==R.id.btn_reboot){
            click.click("重启",3);
            return;
        }
        if(v.getId()==R.id.btn_task_manager){
            click.click("任务管理器",4);
            return;
        }
        if(v.getId()==R.id.btn_clipboard_send || v.getId()==R.id.btn_mac_clipboard_send){
            click.click("发送剪切板",5);
            return;
        }
        if(v.getId()==R.id.btn_mac_spotlight){
            click.click(getString(R.string.function_mac_spotlight), ACTION_MAC_SPOTLIGHT);
            return;
        }
        if(v.getId()==R.id.btn_mac_force_quit){
            click.click(getString(R.string.function_mac_force_quit), ACTION_MAC_FORCE_QUIT);
            return;
        }
        if(v.getId()==R.id.btn_mac_lock_screen){
            click.click(getString(R.string.function_mac_lock_screen), ACTION_MAC_LOCK_SCREEN);
            return;
        }
        if(v.getId()==R.id.btn_clipboard_open){
            click.click("打开剪切板",6);
            return;
        }
        if(v.getId()==R.id.btn_open_setting){
            click.click("打开设置",7);
            return;
        }
        if(v.getId()==R.id.btn_computer){
            click.click("我的电脑",8);
            return;
        }
        if(v.getId()==R.id.btn_win_center){
            click.click("移动中心",9);
            return;
        }
        if(v.getId()==R.id.btn_win_p){
            click.click("win+p",10);
            return;
        }

        if(v.getId()==R.id.btn_display_1){
            click.click("显示器1",11);
            return;
        }
        if(v.getId()==R.id.btn_display_2){
            click.click("显示器2",12);
            return;
        }
        if(v.getId()==R.id.btn_display_3){
            click.click("显示器3",13);
            return;
        }
        if(v.getId()==R.id.btn_display_4){
            click.click("显示器4",14);
            return;
        }
        if(v.getId()==R.id.btn_hdr){
            click.click("HDR开关",15);
            return;
        }

    }

    public interface onClick{
        void click(String title,int index);
    }

    public void setOnClick(onClick onClick) {
        this.click = onClick;
    }
}
