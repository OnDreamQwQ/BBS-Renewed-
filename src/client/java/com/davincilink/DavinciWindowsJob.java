package com.davincilink;

import com.sun.jna.Native;
import com.sun.jna.Pointer;
import com.sun.jna.Structure;
import com.sun.jna.platform.win32.BaseTSD;
import com.sun.jna.platform.win32.Kernel32;
import com.sun.jna.platform.win32.WinNT;
import com.sun.jna.ptr.IntByReference;
import com.sun.jna.win32.StdCallLibrary;
import com.sun.jna.win32.W32APIOptions;

import java.io.IOException;

/** Only newly tab-started processes enter this non-inheritable, kill-on-close Windows job. */
final class DavinciWindowsJob
{
    interface Api extends StdCallLibrary
    {
        Api LIB = Native.load("kernel32", Api.class, W32APIOptions.DEFAULT_OPTIONS);
        WinNT.HANDLE CreateJobObject(Pointer attributes, String name);
        boolean SetInformationJobObject(WinNT.HANDLE job, int type, Structure information, int size);
        boolean AssignProcessToJobObject(WinNT.HANDLE job, WinNT.HANDLE process);
        boolean IsProcessInJob(WinNT.HANDLE process, WinNT.HANDLE job, IntByReference result);
    }

    @Structure.FieldOrder({"processTime", "jobTime", "flags", "minimum", "maximum", "active", "affinity", "priority", "scheduling"})
    public static final class Basic extends Structure
    {
        public long processTime, jobTime;
        public int flags;
        public BaseTSD.SIZE_T minimum = new BaseTSD.SIZE_T(), maximum = new BaseTSD.SIZE_T();
        public int active;
        public BaseTSD.ULONG_PTR affinity = new BaseTSD.ULONG_PTR();
        public int priority, scheduling;
    }

    @Structure.FieldOrder({"basic", "io", "processMemory", "jobMemory", "peakProcess", "peakJob"})
    public static final class Limits extends Structure
    {
        public Basic basic = new Basic();
        public WinNT.IO_COUNTERS io = new WinNT.IO_COUNTERS();
        public BaseTSD.SIZE_T processMemory = new BaseTSD.SIZE_T(), jobMemory = new BaseTSD.SIZE_T();
        public BaseTSD.SIZE_T peakProcess = new BaseTSD.SIZE_T(), peakJob = new BaseTSD.SIZE_T();
    }

    /* Held until the JVM dies. No other process inherits or receives this handle. */
    private static WinNT.HANDLE job;

    private DavinciWindowsJob() {}

    static synchronized void protect(WinNT.HANDLE process) throws IOException
    {
        if (job == null)
        {
            WinNT.HANDLE created = Api.LIB.CreateJobObject(null, null);
            if (created == null) throw failure("CreateJobObject");
            Limits limits = new Limits();
            limits.basic.flags = 0x2000; // JOB_OBJECT_LIMIT_KILL_ON_JOB_CLOSE
            if (!Api.LIB.SetInformationJobObject(created, 9, limits, limits.size()))
            {
                IOException error = failure("SetInformationJobObject");
                Kernel32.INSTANCE.CloseHandle(created);
                throw error;
            }
            job = created;
        }
        if (!Api.LIB.AssignProcessToJobObject(job, process)) throw failure("AssignProcessToJobObject");
        IntByReference assigned = new IntByReference();
        if (!Api.LIB.IsProcessInJob(process, job, assigned) || assigned.getValue() == 0)
            throw failure("Resolve job membership verification");
    }


    /** A failed save must survive JVM exit; future launches receive a new crash-cleanup job. */
    static synchronized void preserve() throws IOException
    {
        if (job == null) return;
        Limits limits = new Limits();
        if (!Api.LIB.SetInformationJobObject(job, 9, limits, limits.size()))
            throw failure("Preserving unsaved Resolve");
        if (!Kernel32.INSTANCE.CloseHandle(job)) throw failure("Closing preserved Resolve job handle");
        job = null;
    }

    private static IOException failure(String operation)
    {
        return new IOException(operation + " failed for tab-owned Resolve: Windows error " + Native.getLastError());
    }
}
