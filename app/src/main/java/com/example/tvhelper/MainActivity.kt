<?xml version="1.0" encoding="utf-8"?>
<ScrollView xmlns:android="http://schemas.android.com/apk/res/android"
    android:layout_width="match_parent"
    android:layout_height="match_parent"
    android:fillViewport="true">

    <LinearLayout
        android:layout_width="match_parent"
        android:layout_height="wrap_content"
        android:orientation="vertical"
        android:padding="20dp">

        <TextView
            android:layout_width="match_parent"
            android:layout_height="wrap_content"
            android:text="Выберите платформу ТВ"
            android:textSize="18sp"
            android:paddingBottom="8dp"/>

        <Spinner
            android:id="@+id/spinner"
            android:layout_width="match_parent"
            android:layout_height="wrap_content"/>

        <Button
            android:id="@+id/startBtn"
            android:layout_width="match_parent"
            android:layout_height="wrap_content"
            android:text="Подготовить / Запустить сервер"/>

        <Button
            android:id="@+id/pickTeamplayBtn"
            android:layout_width="match_parent"
            android:layout_height="wrap_content"
            android:text="Выбрать TeamPlay APK"/>

        <Button
            android:id="@+id/pickTelevizoBtn"
            android:layout_width="match_parent"
            android:layout_height="wrap_content"
            android:text="Выбрать Televizo APK"/>

        <Button
            android:id="@+id/pickTeamplayBtn2"
            android:layout_width="match_parent"
            android:layout_height="wrap_content"
            android:text="Выбрать TeamPlay APK"/>

        <Button
            android:id="@+id/shareFolderBtn"
            android:layout_width="match_parent"
            android:layout_height="wrap_content"
            android:text="Создать / открыть папку обмена"/>

        <Button
            android:id="@+id/addShareFileBtn"
            android:layout_width="match_parent"
            android:layout_height="wrap_content"
            android:text="Добавить файл в обмен"/>

        <Button
            android:id="@+id/proxyBtn"
            android:layout_width="match_parent"
            android:layout_height="wrap_content"
            android:text="Прокси: ВЫКЛ"/>

        <Button
            android:id="@+id/stopBtn"
            android:layout_width="match_parent"
            android:layout_height="wrap_content"
            android:text="Стоп"/>

        <TextView
            android:id="@+id/status"
            android:layout_width="match_parent"
            android:layout_height="wrap_content"
            android:paddingTop="12dp"
            android:textSize="16sp"
            android:text="Готов"/>

        <TextView
            android:id="@+id/instructions"
            android:layout_width="match_parent"
            android:layout_height="wrap_content"
            android:paddingTop="12dp"
            android:textSize="14sp"
            android:text=""/>

        <ImageView
            android:id="@+id/qrImage"
            android:layout_width="220dp"
            android:layout_height="220dp"
            android:layout_gravity="center_horizontal"
            android:paddingTop="12dp"
            android:contentDescription="QR"/>

        <TextView
            android:id="@+id/qrUrl"
            android:layout_width="match_parent"
            android:layout_height="wrap_content"
            android:gravity="center"
            android:textSize="14sp"
            android:paddingTop="4dp"
            android:text=""/>
    </LinearLayout>
</ScrollView>
